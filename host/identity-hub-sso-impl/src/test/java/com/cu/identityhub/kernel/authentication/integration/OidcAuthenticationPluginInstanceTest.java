package com.cu.identityhub.kernel.authentication.integration;

import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.kernel.TestLoginStates;
import com.cu.identityhub.kernel.login.domain.LoginStateContext;
import com.cu.identityhub.plugin.authentication.oidc.OidcDiscoveryClient;
import com.cu.identityhub.plugin.authentication.oidc.OidcDiscoveryDocument;
import com.cu.identityhub.plugin.authentication.oidc.OidcIdTokenValidator;
import com.cu.identityhub.plugin.authentication.oidc.OidcPlugin;
import com.cu.identityhub.plugin.authentication.oidc.OidcPluginConfig;
import com.cu.identityhub.plugin.authentication.oidc.OidcTokenClient;
import com.cu.identityhub.plugin.authentication.oidc.OidcTokenResponse;
import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.host.authentication.internal.repository.AuthenticationPluginInstanceRepository;
import com.cu.identityhub.kernel.login.service.BeginAuthResult;
import com.cu.identityhub.kernel.login.store.LoginStateStore;
import com.cu.identityhub.kernel.login.service.ListAuthResult;
import com.cu.identityhub.kernel.login.service.LoginInitResult;
import com.cu.identityhub.kernel.login.service.LoginService;
import com.nimbusds.jwt.JWTClaimsSet;
import com.cu.identityhub.test.support.MySqlTestSchema;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.util.UriComponentsBuilder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证同一 OIDC 插件的两个认证源实例互不串用配置与用户映射。
 *
 * @author kewen
 * @since 2026-12-05
 */
@SpringBootTest
class OidcAuthenticationPluginInstanceTest {

    private static final MySqlTestSchema SCHEMA = MySqlTestSchema.create();

    @org.junit.jupiter.api.BeforeAll
    static void insertFixtureApplication() {
        TestLoginStates.insertFixtureApplication(
                org.springframework.jdbc.core.simple.JdbcClient.create(SCHEMA.dataSource()));
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", SCHEMA::jdbcUrl);
        registry.add("spring.datasource.username", SCHEMA::username);
        registry.add("spring.datasource.password", SCHEMA::password);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "1");
        registry.add("spring.sql.init.mode", () -> "always");
    }

    @AfterAll
    static void dropSchema() {
        SCHEMA.close();
    }

    @MockitoBean
    OidcDiscoveryClient discoveryClient;
    @MockitoBean
    OidcTokenClient tokenClient;
    @MockitoBean
    OidcIdTokenValidator idTokenValidator;

    @Autowired
    LoginService loginService;
    @Autowired
    LoginStateStore loginStateStore;
    @Autowired
    AuthenticationPluginInstanceRepository instanceRepository;
    @Autowired
    OidcPlugin oidcPlugin;
    @Autowired
    com.cu.identityhub.kernel.authentication.service.AuthenticationCompletionService completionService;
    @Autowired
    JdbcClient jdbcClient;

    @Test
    void twoOidcInstancesUseIndependentConfigAndUserMapping() throws Exception {
        ensureOidcInstanceASecret();
        insertOidcInstanceB();
        mockDiscovery();
        when(tokenClient.exchangeCode(any(OidcPluginConfig.class), any(), any()))
                .thenAnswer(invocation -> {
                    String issuer = ((OidcPluginConfig) invocation.getArgument(0)).getIssuer();
                    OidcTokenResponse response = new OidcTokenResponse();
                    response.setIdToken(issuer.contains("9011") ? "id-token-b" : "id-token-a");
                    return response;
                });
        when(idTokenValidator.validate(any(OidcPluginConfig.class), any(), any()))
                .thenAnswer(invocation -> {
                    String idToken = invocation.getArgument(1, String.class);
                    String subject = "id-token-b".equals(idToken) ? "user1@example.com" : "admin";
                    return new JWTClaimsSet.Builder().subject(subject).build();
                });

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        LoginInitResult init = loginService.initLoginState(TestLoginStates.fixtureApplication(), TestLoginStates.fixtureAuthorizeRequest(), request, response);
        LoginStateContext context = TestLoginStates.context(loginStateStore, init.getLoginStateId());
        ListAuthResult sources = loginService.listFirstAuthns(context);
        context = TestLoginStates.context(loginStateStore, init.getLoginStateId());

        assertThat(sources.getItems()).anySatisfy(item -> {
            assertThat(item.authenticationPluginId()).isEqualTo(OidcPlugin.SYSTEM_PLUGIN_OIDC);
            assertThat(item.authenticationPluginInstanceId()).isEqualTo("oidc");
            assertThat(item.name()).isEqualTo("OIDC Login");
        });
        assertThat(sources.getItems()).anySatisfy(item -> {
            assertThat(item.authenticationPluginId()).isEqualTo(OidcPlugin.SYSTEM_PLUGIN_OIDC);
            assertThat(item.authenticationPluginInstanceId()).isEqualTo("oidc_b");
            assertThat(item.name()).isEqualTo("OIDC Instance B");
        });

        BeginAuthResult beginA = loginService.beginFirstAuth(context, "oidc", null);
        String locationA = beginA.getLocationURL();
        assertThat(authorizationParameter(locationA, "client_id")).isEqualTo("login-plugins-demo");
        assertThat(authorizationParameter(locationA, "redirect_uri"))
                .isEqualTo("http://localhost:9001/api/bff/v2.0/public/authenticate/oidc/callback");

        BeginAuthResult beginB = loginService.beginFirstAuth(context, "oidc_b", null);
        String locationB = beginB.getLocationURL();
        assertThat(authorizationParameter(locationB, "client_id")).isEqualTo("instance-b-client");
        assertThat(authorizationParameter(locationB, "redirect_uri"))
                .isEqualTo("http://localhost:9001/api/bff/v2.0/public/authenticate/oidc_b/callback");

        AuthenticationPluginInstanceBo authA = instanceRepository.findByAuthenticationPluginInstanceId("oidc").orElseThrow();
        AuthenticationPluginInstanceBo authB = instanceRepository.findByAuthenticationPluginInstanceId("oidc_b").orElseThrow();
        AuthResult resultA = handleCallback(authA, locationA);
        AuthResult resultB = handleCallback(authB, locationB);

        assertThat(resultA.principal().username()).isEqualTo("admin");
        assertThat(resultB.principal().username()).isEqualTo("user1");
        assertThat(resultA.principal().userId()).isEqualTo(30001L);
        assertThat(resultA.principal().employeeNo()).isEqualTo("E0001");
        assertThat(resultB.principal().userId()).isEqualTo(30002L);
        assertThat(resultB.principal().employeeNo()).isEqualTo("E0002");

        verify(tokenClient).exchangeCode(org.mockito.ArgumentMatchers.argThat(
                config -> "http://localhost:9010".equals(config.getIssuer())
                        && "login-plugins-demo".equals(config.getClientId())), any(), any());
        verify(tokenClient).exchangeCode(org.mockito.ArgumentMatchers.argThat(
                config -> "http://localhost:9011".equals(config.getIssuer())
                        && "instance-b-client".equals(config.getClientId())), any(), any());
    }

    // 测试不依赖 data/oidc-client-secret.txt，直接给种子实例写入测试用密钥。
    private void ensureOidcInstanceASecret() {
        jdbcClient.sql("""
                UPDATE authentication_plugin_instance
                SET auth_plugin_attributes = '{"issuer":"http://localhost:9010","clientId":"login-plugins-demo","clientSecret":"secret-a","redirectUri":"http://localhost:9001/api/bff/v2.0/public/authenticate/oidc/callback","scopes":["openid","profile","email"]}'
                WHERE authentication_plugin_instance_id = 'oidc'
                """).update();
    }

    private void insertOidcInstanceB() {
        jdbcClient.sql("""
                INSERT INTO authentication_plugin_instance
                    (id, authentication_plugin_instance_id, authentication_plugin_id, name,
                     security_level, enabled, display_order, auth_plugin_attributes, user_field_mapping,
                     create_time, update_time)
                VALUES (70003, 'oidc_b', 'system_plugin_oidc', 'OIDC Instance B',
                        6, 1, 3,
                        '{"issuer":"http://localhost:9011","clientId":"instance-b-client","clientSecret":"secret-b","redirectUri":"http://localhost:9001/api/bff/v2.0/public/authenticate/oidc_b/callback","scopes":["openid"]}',
                        'email', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000)
                """).update();
    }

    private void mockDiscovery() {
        when(discoveryClient.getDocument(any(OidcPluginConfig.class))).thenAnswer(invocation -> {
            String issuer = invocation.getArgument(0, OidcPluginConfig.class).getIssuer();
            OidcDiscoveryDocument document = new OidcDiscoveryDocument();
            document.setIssuer(issuer);
            document.setAuthorizationEndpoint(issuer + "/oauth2/authorize");
            document.setTokenEndpoint(issuer + "/oauth2/token");
            document.setJwksUri(issuer + "/oidc/jwks");
            return document;
        });
    }

    private AuthResult handleCallback(AuthenticationPluginInstanceBo auth, String locationUrl) {
        String state = authorizationParameter(locationUrl, "state");
        // 走宿主编排服务：两阶段回调与轨迹回填的归属校验都在宿主一侧完成。
        return completionService.completeRedirect(oidcPlugin, auth,
                Map.of("state", state, "code", "code-1"), Map.of("oidc_state", state)).result();
    }

    private String authorizationParameter(String url, String name) {
        return UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst(name);
    }
}
