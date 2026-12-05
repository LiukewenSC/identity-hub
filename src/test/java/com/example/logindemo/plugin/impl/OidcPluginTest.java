package com.example.logindemo.plugin.impl;

import com.example.logindemo.config.AppProperties;
import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.model.AuthTrace;
import com.example.logindemo.model.EnterpriseAuth;
import com.example.logindemo.model.OidcAuthContext;
import com.example.logindemo.model.UdAccount;
import com.example.logindemo.oidc.OidcAuthorizationUrlBuilder;
import com.example.logindemo.oidc.OidcIdTokenValidator;
import com.example.logindemo.oidc.OidcPluginConfig;
import com.example.logindemo.oidc.OidcTokenClient;
import com.example.logindemo.oidc.OidcTokenResponse;
import com.example.logindemo.plugin.AuthResult;
import com.example.logindemo.plugin.RedirectCallbackRequest;
import com.example.logindemo.repository.AuthTraceRepository;
import com.example.logindemo.repository.OidcAuthContextRepository;
import com.example.logindemo.service.impl.LocalUserResolver;
import com.example.logindemo.service.impl.OidcProtocolContextService;
import com.example.logindemo.service.impl.OidcTraceService;
import com.nimbusds.jwt.JWTClaimsSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证 OIDC 插件授权 URL、回调成功与失败路径。
 *
 * @author kewen
 * @since 2026-12-05
 */
class OidcPluginTest {

    private final AppProperties properties = new AppProperties();
    private final AuthTraceRepository authTraceRepository = mock(AuthTraceRepository.class);
    private final OidcAuthContextRepository contextRepository = mock(OidcAuthContextRepository.class);
    private final OidcProtocolContextService protocolContextService = mock(OidcProtocolContextService.class);
    private final OidcAuthorizationUrlBuilder authorizationUrlBuilder = mock(OidcAuthorizationUrlBuilder.class);
    private final OidcTokenClient tokenClient = mock(OidcTokenClient.class);
    private final OidcIdTokenValidator idTokenValidator = mock(OidcIdTokenValidator.class);
    private final LocalUserResolver localUserResolver = mock(LocalUserResolver.class);
    private final OidcTraceService traceService = mock(OidcTraceService.class);
    private OidcPlugin plugin;

    @BeforeEach
    void setUp() {
        properties.setTraceTtlSeconds(3600);
        plugin = new OidcPlugin(properties, authTraceRepository, contextRepository,
                protocolContextService, authorizationUrlBuilder, tokenClient,
                idTokenValidator, localUserResolver, traceService);
    }

    @Test
    void buildsAuthorizationUrlAndPersistsContext() {
        OidcAuthContext context = new OidcAuthContext();
        context.setTraceId("trace-1");
        when(protocolContextService.createContext("trace-1", 3600)).thenReturn(context);
        when(authorizationUrlBuilder.build(any(OidcPluginConfig.class), eq(context)))
                .thenReturn("http://localhost:9010/oauth2/authorize");

        assertThat(plugin.buildAuthUrl(oidcAuth("oidc", "http://localhost:9010"), "trace-1", null))
                .isEqualTo("http://localhost:9010/oauth2/authorize");
        verify(contextRepository).save(context);
    }

    @Test
    void completesCallbackAndReturnsFlowIdentifiers() throws Exception {
        EnterpriseAuth auth = oidcAuth("oidc", "http://localhost:9010");
        OidcAuthContext context = context();
        AuthTrace trace = trace(auth);
        UdAccount account = account();
        OidcTokenResponse tokenResponse = new OidcTokenResponse();
        tokenResponse.setIdToken("id-token");
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject("admin")
                .claim("name", "Administrator")
                .build();
        when(contextRepository.findByState("state-1")).thenReturn(Optional.of(context));
        when(authTraceRepository.findById("trace-1")).thenReturn(Optional.of(trace));
        when(tokenClient.exchangeCode(any(OidcPluginConfig.class), eq("code-1"), eq("verifier-1")))
                .thenReturn(tokenResponse);
        when(idTokenValidator.validate(any(OidcPluginConfig.class), eq("id-token"), eq("nonce-1")))
                .thenReturn(claims);
        when(localUserResolver.resolve("admin", "username")).thenReturn(account);
        when(traceService.markAuthenticated(eq(context), eq(trace), eq(account), eq("admin"), eq("Administrator")))
                .thenReturn(trace);

        AuthResult result = plugin.handleCallback(new RedirectCallbackRequest(
                auth, null, Map.of("state", "state-1", "code", "code-1"),
                Map.of("oidc_state", "state-1")));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getTraceId()).isEqualTo("trace-1");
        assertThat(result.getLoginStateId()).isEqualTo("login-1");
        verify(traceService).markAuthenticated(context, trace, account, "admin", "Administrator");
    }

    @Test
    void rejectsUnknownStateWithoutExchangingCode() {
        when(contextRepository.findByState("bad-state")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> plugin.handleCallback(new RedirectCallbackRequest(
                oidcAuth("oidc", "http://localhost:9010"), null,
                Map.of("state", "bad-state", "code", "code-1"),
                Map.of("oidc_state", "bad-state"))))
                .isInstanceOf(BusinessException.class);
        verify(tokenClient, never()).exchangeCode(any(), any(), any());
    }

    @Test
    void rejectsCallbackWhenStateCookieDoesNotMatch() {
        assertThatThrownBy(() -> plugin.handleCallback(new RedirectCallbackRequest(
                oidcAuth("oidc", "http://localhost:9010"), null,
                Map.of("state", "state-1", "code", "code-1"),
                Map.of("oidc_state", "other-state"))))
                .isInstanceOf(BusinessException.class);
        verify(contextRepository, never()).findByState(any());
    }

    @Test
    void mapsIdpErrorToFailureWithoutExchangingCode() {
        AuthResult result = plugin.handleCallback(new RedirectCallbackRequest(
                oidcAuth("oidc", "http://localhost:9010"), null,
                Map.of("state", "state-1", "error", "access_denied"),
                Map.of("oidc_state", "state-1")));

        assertThat(result.isSuccess()).isFalse();
        verify(tokenClient, never()).exchangeCode(any(), any(), any());
    }

    private OidcAuthContext context() {
        OidcAuthContext context = new OidcAuthContext();
        context.setTraceId("trace-1");
        context.setState("state-1");
        context.setNonce("nonce-1");
        context.setCodeVerifier("verifier-1");
        return context;
    }

    private AuthTrace trace(EnterpriseAuth auth) {
        AuthTrace trace = new AuthTrace();
        trace.setTraceId("trace-1");
        trace.setAuthenticationPluginId(auth.getAuthenticationPluginId());
        trace.setEnterpriseAuthId(auth.getEnterpriseAuthId());
        trace.setLoginStateId("login-1");
        return trace;
    }

    private UdAccount account() {
        UdAccount account = new UdAccount();
        account.setUuid("usr_admin_001");
        account.setUsername("admin");
        account.setDisplayName("Administrator");
        return account;
    }

    private EnterpriseAuth oidcAuth(String enterpriseAuthId, String issuer) {
        EnterpriseAuth auth = new EnterpriseAuth();
        auth.setEnterpriseAuthUuid("auth_uuid_" + enterpriseAuthId);
        auth.setEnterpriseAuthId(enterpriseAuthId);
        auth.setAuthenticationPluginId("system_plugin_oidc");
        auth.setUserFieldMapping("username");
        auth.setAuthPluginAttributes("""
                {
                  "issuer":"%s",
                  "clientId":"login-plugins-demo",
                  "clientSecret":"secret",
                  "redirectUri":"http://localhost:9001/api/bff/v2.0/public/authenticate/%s/callback"
                }
                """.formatted(issuer, enterpriseAuthId));
        return auth;
    }
}
