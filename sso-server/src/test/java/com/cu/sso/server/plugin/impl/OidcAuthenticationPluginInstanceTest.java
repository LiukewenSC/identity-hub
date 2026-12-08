package com.cu.sso.server.plugin.impl;

import com.cu.sso.server.model.AuthenticationPluginInstance;
import com.cu.sso.server.model.LoginState;
import com.cu.sso.plugin.oidc.OidcDiscoveryClient;
import com.cu.sso.plugin.oidc.OidcDiscoveryDocument;
import com.cu.sso.plugin.oidc.OidcIdTokenValidator;
import com.cu.sso.plugin.oidc.OidcPlugin;
import com.cu.sso.plugin.oidc.OidcPluginConfig;
import com.cu.sso.plugin.oidc.OidcTokenClient;
import com.cu.sso.plugin.oidc.OidcTokenResponse;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.server.repository.AuthenticationPluginInstanceRepository;
import com.cu.sso.server.repository.LoginStateRepository;
import com.cu.sso.server.service.BeginAuthResult;
import com.cu.sso.server.service.ListAuthResult;
import com.cu.sso.server.service.LoginInitResult;
import com.cu.sso.server.service.LoginService;
import com.nimbusds.jwt.JWTClaimsSet;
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

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        Path database = Files.createTempFile("oidc-instance", ".db");
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + database.toAbsolutePath());
        registry.add("spring.sql.init.mode", () -> "always");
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
    LoginStateRepository loginStateRepository;
    @Autowired
    AuthenticationPluginInstanceRepository instanceRepository;
    @Autowired
    OidcPlugin oidcPlugin;
    @Autowired
    com.cu.sso.server.service.impl.AuthenticationCompletionService completionService;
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
        LoginInitResult init = loginService.initLoginState(null, request, response);
        LoginState loginState = loginStateRepository.findById(init.getLoginStateId()).orElseThrow();
        ListAuthResult sources = loginService.listFirstAuthns(loginState);

        assertThat(sources.getItems()).anySatisfy(item -> {
            assertThat(item.getAuthenticationPluginId()).isEqualTo("system_plugin_oidc");
            assertThat(item.getAuthenticationPluginInstanceId()).isEqualTo("oidc");
            assertThat(item.getName()).isEqualTo("OIDC Login");
        });
        assertThat(sources.getItems()).anySatisfy(item -> {
            assertThat(item.getAuthenticationPluginId()).isEqualTo("system_plugin_oidc");
            assertThat(item.getAuthenticationPluginInstanceId()).isEqualTo("oidc_b");
            assertThat(item.getName()).isEqualTo("OIDC Instance B");
        });

        BeginAuthResult beginA = loginService.beginFirstAuth(loginState, "oidc", null);
        String locationA = beginA.getLocationURL();
        assertThat(authorizationParameter(locationA, "client_id")).isEqualTo("login-plugins-demo");
        assertThat(authorizationParameter(locationA, "redirect_uri"))
                .isEqualTo("http://localhost:9001/api/bff/v2.0/public/authenticate/oidc/callback");

        BeginAuthResult beginB = loginService.beginFirstAuth(loginState, "oidc_b", null);
        String locationB = beginB.getLocationURL();
        assertThat(authorizationParameter(locationB, "client_id")).isEqualTo("instance-b-client");
        assertThat(authorizationParameter(locationB, "redirect_uri"))
                .isEqualTo("http://localhost:9001/api/bff/v2.0/public/authenticate/oidc_b/callback");

        AuthenticationPluginInstance authA = instanceRepository.findByAuthenticationPluginInstanceId("oidc").orElseThrow();
        AuthenticationPluginInstance authB = instanceRepository.findByAuthenticationPluginInstanceId("oidc_b").orElseThrow();
        String traceIdA = beginA.getTraceId();
        String traceIdB = beginB.getTraceId();

        AuthResult resultA = handleCallback(authA, traceIdA);
        AuthResult resultB = handleCallback(authB, traceIdB);

        assertThat(resultA.isSuccess()).isTrue();
        assertThat(resultA.getUsername()).isEqualTo("admin");
        assertThat(resultB.isSuccess()).isTrue();
        assertThat(resultB.getUsername()).isEqualTo("user1");
        assertThat(resultA.getUserId()).isEqualTo(1L);
        assertThat(resultA.getEmployeeNo()).isEqualTo("E0001");
        assertThat(resultB.getUserId()).isEqualTo(2L);
        assertThat(resultB.getEmployeeNo()).isEqualTo("E0002");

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
                    (authentication_plugin_instance_uuid, authentication_plugin_instance_id, authentication_plugin_id, name,
                     security_level, enabled, display_order, auth_plugin_attributes, user_field_mapping)
                VALUES ('auth_uuid_oidc_b', 'oidc_b', 'system_plugin_oidc', 'OIDC Instance B',
                        6, 1, 3,
                        '{"issuer":"http://localhost:9011","clientId":"instance-b-client","clientSecret":"secret-b","redirectUri":"http://localhost:9001/api/bff/v2.0/public/authenticate/oidc_b/callback","scopes":["openid"]}',
                        'email')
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

    private AuthResult handleCallback(AuthenticationPluginInstance auth, String traceId) {
        String state = jdbcClient.sql("""
                SELECT state FROM oidc_auth_context WHERE trace_id = :traceId
                """)
                .param("traceId", traceId)
                .query(String.class)
                .single();
        // 走宿主编排服务：两阶段回调与轨迹回填的归属校验都在宿主一侧完成。
        return completionService.completeRedirect(oidcPlugin, auth,
                Map.of("state", state, "code", "code-1"), Map.of("oidc_state", state));
    }

    private String authorizationParameter(String url, String name) {
        return UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst(name);
    }
}
