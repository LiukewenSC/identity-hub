package com.example.logindemo.plugin.impl;

import com.example.logindemo.model.EnterpriseAuth;
import com.example.logindemo.model.LoginState;
import com.example.logindemo.oidc.OidcDiscoveryClient;
import com.example.logindemo.oidc.OidcDiscoveryDocument;
import com.example.logindemo.oidc.OidcIdTokenValidator;
import com.example.logindemo.oidc.OidcPluginConfig;
import com.example.logindemo.oidc.OidcTokenClient;
import com.example.logindemo.oidc.OidcTokenResponse;
import com.example.logindemo.plugin.AuthResult;
import com.example.logindemo.plugin.RedirectCallbackRequest;
import com.example.logindemo.repository.EnterpriseAuthRepository;
import com.example.logindemo.repository.LoginStateRepository;
import com.example.logindemo.service.BeginAuthResult;
import com.example.logindemo.service.ListAuthResult;
import com.example.logindemo.service.LoginInitResult;
import com.example.logindemo.service.LoginService;
import com.nimbusds.jwt.JWTClaimsSet;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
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
class OidcAuthenticationSourceInstanceTest {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        Path database = Files.createTempFile("oidc-instance", ".db");
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + database.toAbsolutePath());
        registry.add("spring.sql.init.mode", () -> "always");
    }

    @MockBean
    OidcDiscoveryClient discoveryClient;
    @MockBean
    OidcTokenClient tokenClient;
    @MockBean
    OidcIdTokenValidator idTokenValidator;

    @Autowired
    LoginService loginService;
    @Autowired
    LoginStateRepository loginStateRepository;
    @Autowired
    EnterpriseAuthRepository enterpriseAuthRepository;
    @Autowired
    OidcPlugin oidcPlugin;
    @Autowired
    JdbcClient jdbcClient;

    @Test
    void twoOidcInstancesUseIndependentConfigAndUserMapping() throws Exception {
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
            assertThat(item.getEnterpriseAuthId()).isEqualTo("oidc");
            assertThat(item.getName()).isEqualTo("OIDC Login");
        });
        assertThat(sources.getItems()).anySatisfy(item -> {
            assertThat(item.getAuthenticationPluginId()).isEqualTo("system_plugin_oidc");
            assertThat(item.getEnterpriseAuthId()).isEqualTo("oidc_b");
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

        EnterpriseAuth authA = enterpriseAuthRepository.findByEnterpriseAuthId("oidc").orElseThrow();
        EnterpriseAuth authB = enterpriseAuthRepository.findByEnterpriseAuthId("oidc_b").orElseThrow();
        String traceIdA = beginA.getTraceId();
        String traceIdB = beginB.getTraceId();

        AuthResult resultA = handleCallback(authA, traceIdA);
        AuthResult resultB = handleCallback(authB, traceIdB);

        assertThat(resultA.isSuccess()).isTrue();
        assertThat(resultA.getUsername()).isEqualTo("admin");
        assertThat(resultB.isSuccess()).isTrue();
        assertThat(resultB.getUsername()).isEqualTo("user1");
        assertThat(resultA.getUserUuid()).isEqualTo("usr_admin_001");
        assertThat(resultB.getUserUuid()).isEqualTo("usr_user1_001");

        verify(tokenClient).exchangeCode(org.mockito.ArgumentMatchers.argThat(
                config -> "http://localhost:9010".equals(config.getIssuer())
                        && "login-plugins-demo".equals(config.getClientId())), any(), any());
        verify(tokenClient).exchangeCode(org.mockito.ArgumentMatchers.argThat(
                config -> "http://localhost:9011".equals(config.getIssuer())
                        && "instance-b-client".equals(config.getClientId())), any(), any());
    }

    private void insertOidcInstanceB() {
        jdbcClient.sql("""
                INSERT INTO enterprise_auth
                    (enterprise_auth_uuid, enterprise_auth_id, authentication_plugin_id, name,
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

    private AuthResult handleCallback(EnterpriseAuth auth, String traceId) {
        String state = jdbcClient.sql("""
                SELECT state FROM oidc_auth_context WHERE trace_id = :traceId
                """)
                .param("traceId", traceId)
                .query(String.class)
                .single();
        return oidcPlugin.handleCallback(new RedirectCallbackRequest(
                auth, traceId, Map.of("state", state, "code", "code-1"),
                Map.of("oidc_state", state)));
    }

    private String authorizationParameter(String url, String name) {
        return UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst(name);
    }
}
