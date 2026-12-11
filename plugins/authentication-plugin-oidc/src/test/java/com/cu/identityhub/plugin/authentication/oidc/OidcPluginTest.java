package com.cu.identityhub.plugin.authentication.oidc;

import com.cu.identityhub.plugin.authentication.core.host.PluginBootstrap;
import com.cu.identityhub.plugin.authentication.core.host.ExternalIdentityResolver;
import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthTraceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticatedPrincipal;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.model.RedirectCallbackRequest;
import com.nimbusds.jwt.JWTClaimsSet;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证 OIDC 插件的授权 URL 构造与两阶段回调；插件不再接触认证轨迹。
 *
 * @author kewen
 * @since 2026-12-05
 */
class OidcPluginTest {

    private static final String ISSUER = "http://localhost:9010";

    private final OidcAuthContextStore contextStore = mock(OidcAuthContextStore.class);
    private final OidcProtocolContextService protocolContextService = mock(OidcProtocolContextService.class);
    private final OidcAuthorizationUrlBuilder authorizationUrlBuilder = mock(OidcAuthorizationUrlBuilder.class);
    private final OidcTokenClient tokenClient = mock(OidcTokenClient.class);
    private final OidcIdTokenValidator idTokenValidator = mock(OidcIdTokenValidator.class);
    private final ExternalIdentityResolver externalIdentityResolver = mock(ExternalIdentityResolver.class);
    private final AuthenticationPluginInstanceView auth = oidcSource("oidc");
    private OidcPlugin plugin;

    @BeforeEach
    void setUp() {
        plugin = new OidcPlugin(contextStore, protocolContextService, authorizationUrlBuilder,
                tokenClient, idTokenValidator, externalIdentityResolver);
        plugin.initialize(new PluginBootstrap(null, 3600, Map.of()));
    }

    @Test
    void usesHostProvidedTraceTtlForContext() {
        OidcAuthContext context = new OidcAuthContext();
        context.setTraceId("trace-1");
        when(protocolContextService.createContext("trace-1", 3600)).thenReturn(context);
        when(authorizationUrlBuilder.build(any(OidcPluginConfig.class), eq(context)))
                .thenReturn("http://localhost:9010/oauth2/authorize");

        assertThat(plugin.buildAuthUrl(auth, "trace-1", null))
                .isEqualTo("http://localhost:9010/oauth2/authorize");
        verify(contextStore).save(context);
    }

    @Test
    void resolvesTraceIdWithoutConsumingContext() {
        when(contextStore.findByState("state-1")).thenReturn(Optional.of(context()));

        assertThat(plugin.resolveTraceId(request(Map.of("state", "state-1")))).contains("trace-1");
        verify(contextStore, never()).consumeByState(any());
    }

    @Test
    void completesCallbackConsumesContextAndReturnsProtocolSubject() throws Exception {
        OidcAuthContext context = context();
        OidcTokenResponse tokenResponse = new OidcTokenResponse();
        tokenResponse.setIdToken("id-token");
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject("admin")
                .claim("name", "Administrator")
                .build();
        when(contextStore.findByState("state-1")).thenReturn(Optional.of(context));
        when(contextStore.consumeByState("state-1")).thenReturn(1);
        when(tokenClient.exchangeCode(any(OidcPluginConfig.class), eq("code-1"), eq("verifier-1")))
                .thenReturn(tokenResponse);
        when(idTokenValidator.validate(any(OidcPluginConfig.class), eq("id-token"), eq("nonce-1")))
                .thenReturn(claims);
        when(externalIdentityResolver.resolve(auth, "admin"))
                .thenReturn(Optional.of(new AuthenticatedPrincipal(1L, "E0001", "admin", "Administrator")));

        AuthResult result = plugin.evaluateCallback(
                request(Map.of("state", "state-1", "code", "code-1")), traceView());

        assertThat(result.principal().username()).isEqualTo("admin");
        assertThat(result.principal().userId()).isEqualTo(1L);
        assertThat(result.principal().employeeNo()).isEqualTo("E0001");
        assertThat(result.externalSubject()).isEqualTo("admin");
        // traceId 与 loginStateId 由宿主回填，插件不再回显。
        verify(contextStore).consumeByState("state-1");
    }

    @Test
    void rejectsUnknownStateWithoutExchangingCode() {
        when(contextStore.findByState("bad-state")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> plugin.evaluateCallback(
                request(Map.of("state", "bad-state", "code", "code-1")), traceView()))
                .isInstanceOf(AuthenticationException.class);
        verify(tokenClient, never()).exchangeCode(any(), any(), any());
    }

    @Test
    void rejectsCallbackWhenStateCookieDoesNotMatch() {
        RedirectCallbackRequest request = new RedirectCallbackRequest(auth,
                Map.of("state", "state-1", "code", "code-1"), Map.of("oidc_state", "other-state"));

        assertThatThrownBy(() -> plugin.evaluateCallback(request, traceView()))
                .isInstanceOf(AuthenticationException.class);
        verify(contextStore, never()).findByState(any());
    }

    @Test
    void mapsIdpErrorToFailureWithoutExchangingCode() {
        when(contextStore.findByState("state-1")).thenReturn(Optional.of(context()));

        assertThatThrownBy(() -> plugin.evaluateCallback(
                request(Map.of("state", "state-1", "error", "access_denied")), traceView()))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo("AUTHENTICATION_FAILED"));
        verify(tokenClient, never()).exchangeCode(any(), any(), any());
    }

    @Test
    void rejectsContextBelongingToAnotherTrace() {
        when(contextStore.findByState("state-1")).thenReturn(Optional.of(context()));

        AuthTraceView otherTrace = new AuthTraceView("trace-2", "login-1", "oidc",
                null, 0L, Long.MAX_VALUE);

        assertThatThrownBy(() -> plugin.evaluateCallback(request(Map.of("state", "state-1")), otherTrace))
                .isInstanceOf(AuthenticationException.class);
        verify(tokenClient, never()).exchangeCode(any(), any(), any());
    }

    /** 构造回调请求；浏览器绑定 Cookie 默认与 state 一致。 */
    private RedirectCallbackRequest request(Map<String, String> parameters) {
        String state = parameters.get("state");
        return new RedirectCallbackRequest(auth, parameters,
                state == null ? Map.of() : Map.of("oidc_state", state));
    }

    private OidcAuthContext context() {
        OidcAuthContext context = new OidcAuthContext();
        context.setTraceId("trace-1");
        context.setState("state-1");
        context.setNonce("nonce-1");
        context.setCodeVerifier("verifier-1");
        return context;
    }

    private AuthTraceView traceView() {
        return new AuthTraceView("trace-1", "login-1", "oidc",
                null, 0L, Long.MAX_VALUE);
    }

    private AuthenticationPluginInstanceView oidcSource(String authenticationPluginInstanceId) {
        return new AuthenticationPluginInstanceView(authenticationPluginInstanceId, OidcPlugin.SYSTEM_PLUGIN_OIDC, "OIDC Login", """
                {
                  "issuer":"%s",
                  "clientId":"login-plugins-demo",
                  "clientSecret":"secret",
                  "redirectUri":"http://localhost:9001/api/bff/v2.0/public/authenticate/%s/callback"
                }
                """.formatted(ISSUER, authenticationPluginInstanceId));
    }
}
