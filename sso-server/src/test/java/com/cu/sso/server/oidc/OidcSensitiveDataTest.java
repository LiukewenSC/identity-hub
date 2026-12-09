package com.cu.sso.server.oidc;

import com.cu.sso.plugin.core.RedirectAuthenticationPlugin;
import com.cu.sso.plugin.core.exception.AuthenticationException;
import com.cu.sso.plugin.core.model.RedirectCallbackRequest;
import com.cu.sso.server.authentication.api.RedirectCallbackController;
import com.cu.sso.server.config.AppProperties;
import com.cu.sso.server.authentication.domain.AuthTrace;
import com.cu.sso.server.authentication.domain.AuthenticationPluginInstance;
import com.cu.sso.server.authentication.domain.TraceStatus;
import com.cu.sso.core.cache.CacheEntry;
import com.cu.sso.server.authentication.repository.AuthenticationPluginInstanceRepository;
import com.cu.sso.server.authentication.store.AuthTraceStore;
import com.cu.sso.server.authentication.service.AuthenticationCompletionService;
import com.cu.sso.plugin.core.PluginRegistry;
import jakarta.servlet.http.Cookie;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.cu.sso.plugin.core.exception.AuthenticationPluginErrors;

/**
 * 验证回调失败时的跳转与日志不泄露授权码、state 等协议材料。
 * 插件自身的日志不泄露由 authentication-plugin-oidc 模块的同名测试覆盖。
 *
 * @author kewen
 * @since 2026-12-05
 */
class OidcSensitiveDataTest {

    @Test
    void callbackFailureDoesNotLeakProtocolMaterials() throws Exception {
        RedirectAuthenticationPlugin plugin = mock(RedirectAuthenticationPlugin.class);
        when(plugin.callbackCookieName()).thenReturn("oidc_state");
        when(plugin.authenticationPluginId()).thenReturn("system_plugin_oidc");
        when(plugin.resolveTraceId(any(RedirectCallbackRequest.class)))
                .thenReturn(Optional.of("trace-1"));
        when(plugin.evaluateCallback(any(RedirectCallbackRequest.class), any()))
                .thenThrow(AuthenticationException.failed(
                        AuthenticationPluginErrors.OIDC_INVALID_ID_TOKEN));

        AuthTraceStore traceStore = mock(AuthTraceStore.class);
        when(traceStore.findById("trace-1")).thenReturn(Optional.of(new CacheEntry<>(pendingTrace(), "rev")));

        AuthenticationPluginInstanceRepository instanceRepository = mock(AuthenticationPluginInstanceRepository.class);
        when(instanceRepository.findByAuthenticationPluginInstanceId("oidc"))
                .thenReturn(Optional.of(instance()));
        PluginRegistry pluginRegistry = mock(PluginRegistry.class);
        when(pluginRegistry.findByAuthenticationPluginId("system_plugin_oidc"))
                .thenReturn(Optional.of(plugin));

        AppProperties properties = new AppProperties();
        properties.setFrontendBaseUrl("http://localhost:9001/frontend/login/");
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new RedirectCallbackController(
                instanceRepository, pluginRegistry, properties,
                new AuthenticationCompletionService(traceStore))).build();

        String location = mockMvc.perform(get("/api/bff/v2.0/public/authenticate/oidc/callback")
                        .cookie(new Cookie("oidc_state", "sensitive-state"))
                        .param("code", "sensitive-code")
                        .param("state", "sensitive-state"))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getHeader("Location");

        assertThat(location).contains("error=OIDC_INVALID_ID_TOKEN")
                .doesNotContain("sensitive-code", "sensitive-state", "id-token", "client-secret");
    }

    private AuthTrace pendingTrace() {
        AuthTrace trace = new AuthTrace();
        trace.setTraceId("trace-1");
        trace.setAuthenticationPluginId("system_plugin_oidc");
        trace.setAuthenticationPluginInstanceId("oidc");
        trace.setAuthenticationPluginInstanceUuid("auth_uuid_oidc");
        trace.setLoginStateId("login-1");
        trace.setStatus(TraceStatus.PENDING);
        trace.setCreatedAt(1L);
        trace.setExpiresAt(4102444800L);
        return trace;
    }

    private AuthenticationPluginInstance instance() {
        AuthenticationPluginInstance auth = new AuthenticationPluginInstance();
        auth.setAuthenticationPluginInstanceUuid("auth_uuid_oidc");
        auth.setAuthenticationPluginInstanceId("oidc");
        auth.setAuthenticationPluginId("system_plugin_oidc");
        auth.setName("OIDC Login");
        auth.setSecurityLevel(5);
        auth.setEnabled(true);
        auth.setDisplayOrder(2);
        auth.setUserFieldMapping("username");
        auth.setAuthPluginAttributes("""
                {
                  "issuer":"http://localhost:9010",
                  "clientId":"login-plugins-demo",
                  "clientSecret":"sensitive-client-secret",
                  "redirectUri":"http://localhost:9001/api/bff/v2.0/public/authenticate/oidc/callback"
                }
                """);
        return auth;
    }
}
