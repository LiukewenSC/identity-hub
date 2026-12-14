package com.cu.identityhub.kernel.authentication.api;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import com.cu.identityhub.kernel.config.AppProperties;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.kernel.authentication.domain.AuthTrace;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.kernel.authentication.domain.TraceStatus;
import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.kernel.authentication.service.AuthenticationCompletionService;
import com.cu.identityhub.kernel.authentication.store.AuthTraceStore;
import com.cu.identityhub.plugin.authentication.core.AuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.plugin.authentication.core.PluginRegistry;
import com.cu.identityhub.plugin.authentication.core.RedirectAuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.model.RedirectCallbackRequest;
import com.cu.identityhub.host.authentication.AuthenticationSourceQueryService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证通用跳转回调控制器的实例分发、GET/POST 支持与 Cookie 清理。
 *
 * @author kewen
 * @since 2026-12-05
 */
class RedirectCallbackControllerTest {

    private AuthenticationSourceQueryService instanceRepository;
    private PluginRegistry pluginRegistry;
    private RedirectAuthenticationPlugin redirectPlugin;
    private AppProperties properties;
    private AuthTraceStore authTraceStore;
    private AuthenticationCompletionService completionService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        instanceRepository = mock(AuthenticationSourceQueryService.class);
        pluginRegistry = mock(PluginRegistry.class);
        redirectPlugin = mock(RedirectAuthenticationPlugin.class);
        authTraceStore = mock(AuthTraceStore.class);
        properties = new AppProperties();
        properties.setFrontendBaseUrl("http://localhost:9001/frontend/login/");
        when(instanceRepository.findByIdIncludingDisabled("oidc")).thenReturn(Optional.of(instance()));
        when(pluginRegistry.findByAuthenticationPluginId("system_plugin_oidc"))
                .thenReturn(Optional.of(redirectPlugin));
        when(redirectPlugin.callbackCookieName()).thenReturn("oidc_state");
        when(redirectPlugin.authenticationPluginId()).thenReturn("system_plugin_oidc");
        // 两阶段契约：插件先解析轨迹标识，宿主核验后才把轨迹视图交给插件求值。
        when(redirectPlugin.resolveTraceId(any(RedirectCallbackRequest.class)))
                .thenReturn(Optional.of("trace-1"));
        when(authTraceStore.findById("trace-1")).thenReturn(Optional.of(new CacheEntry<>(authTrace(), "rev")));
        // 用真实编排服务包裹被 mock 的插件与仓储，保留两阶段的失败语义。
        when(authTraceStore.replace(any(), anyString())).thenReturn(true);
        completionService = new AuthenticationCompletionService(authTraceStore, mock(com.cu.identityhub.host.userdirectory.LoginFailureService.class));
        mockMvc = MockMvcBuilders.standaloneSetup(new RedirectCallbackController(
                instanceRepository, pluginRegistry, properties, completionService, command -> { })).build();
    }

    @Test
    void dispatchesGetCallbackAndClearsProtocolCookie() throws Exception {
        when(redirectPlugin.evaluateCallback(any(RedirectCallbackRequest.class), any()))
                .thenReturn(AuthResult.success("admin", 1L, "E0001", "Administrator"));

        mockMvc.perform(get("/api/bff/v2.0/public/authenticate/oidc/callback")
                        .cookie(new Cookie("oidc_state", "state-1"))
                        .param("code", "code-1")
                        .param("state", "state-1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location",
                        "http://localhost:9001/frontend/login/#/auth/callback?loginStateId=login-1&traceId=trace-1"))
                .andExpect(result -> assertThat(result.getResponse().getCookies())
                        .anySatisfy(cookie -> {
                            assertThat(cookie.getName()).isEqualTo("oidc_state");
                            assertThat(cookie.getValue()).isEmpty();
                        }));
    }

    @Test
    void dispatchesPostCallback() throws Exception {
        when(redirectPlugin.evaluateCallback(any(RedirectCallbackRequest.class), any()))
                .thenReturn(AuthResult.success("admin", 1L, "E0001", "Administrator"));

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/oidc/callback")
                        .param("SAMLResponse", "response-1")
                        .param("RelayState", "state-1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location",
                        "http://localhost:9001/frontend/login/#/auth/callback?loginStateId=login-1&traceId=trace-1"));

        verify(redirectPlugin).evaluateCallback(any(RedirectCallbackRequest.class), any());
    }

    @Test
    void redirectsUnknownAuthenticationPluginInstanceWithoutCallingPlugin() throws Exception {
        when(instanceRepository.findByIdIncludingDisabled("missing")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/bff/v2.0/public/authenticate/missing/callback")
                        .param("state", "state-1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location",
                        "http://localhost:9001/frontend/login/#/auth/callback?error=AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND"));
    }

    // 禁用实例必须在插件解析轨迹之前被拒绝，避免调用插件协议逻辑。
    @Test
    void rejectsDisabledAuthenticationPluginInstanceWithoutCallingPlugin() throws Exception {
        AuthenticationPluginInstanceBo disabled = instance();
        disabled.setEnabled(false);
        when(instanceRepository.findByIdIncludingDisabled("oidc")).thenReturn(Optional.of(disabled));

        mockMvc.perform(get("/api/bff/v2.0/public/authenticate/oidc/callback")
                        .param("state", "state-1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location",
                        "http://localhost:9001/frontend/login/#/auth/callback?error=AUTHENTICATION_PLUGIN_INSTANCE_DISABLED"));

        verify(redirectPlugin, never()).resolveTraceId(any(RedirectCallbackRequest.class));
    }

    @Test
    void rejectsInlinePluginCallback() throws Exception {
        AuthenticationPlugin inlinePlugin = mock(AuthenticationPlugin.class);
        when(pluginRegistry.findByAuthenticationPluginId("system_plugin_oidc"))
                .thenReturn(Optional.of(inlinePlugin));

        mockMvc.perform(get("/api/bff/v2.0/public/authenticate/oidc/callback")
                        .cookie(new Cookie("oidc_state", "state-1"))
                        .param("state", "state-1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location",
                        "http://localhost:9001/frontend/login/#/auth/callback?error=PLUGIN_TYPE_MISMATCH"));
    }

    @Test
    void clearsCookieWhenPluginRejectsDuplicateCallback() throws Exception {
        when(redirectPlugin.evaluateCallback(any(RedirectCallbackRequest.class), any()))
                .thenThrow(new BusinessException(AuthenticationPluginErrors.OIDC_INVALID_STATE));

        mockMvc.perform(get("/api/bff/v2.0/public/authenticate/oidc/callback")
                        .cookie(new Cookie("oidc_state", "state-1"))
                        .param("state", "state-1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location",
                        "http://localhost:9001/frontend/login/#/auth/callback?error=OIDC_INVALID_STATE"))
                .andExpect(result -> assertThat(result.getResponse().getCookies())
                        .anySatisfy(cookie -> {
                            assertThat(cookie.getName()).isEqualTo("oidc_state");
                            assertThat(cookie.getValue()).isEmpty();
                        }));
    }

    private AuthTrace authTrace() {
        AuthTrace trace = new AuthTrace();
        trace.setTraceId("trace-1");
        trace.setAuthenticationPluginId("system_plugin_oidc");
        trace.setAuthenticationPluginInstanceId("oidc");
        trace.setLoginStateId("login-1");
        trace.setStatus(TraceStatus.PENDING);
        trace.setCreatedAt(1L);
        trace.setExpiresAt(4102444800L);
        return trace;
    }

    private AuthenticationPluginInstanceBo instance() {
        AuthenticationPluginInstanceBo auth = new AuthenticationPluginInstanceBo();
        auth.setAuthenticationPluginInstanceId("oidc");
        auth.setAuthenticationPluginId("system_plugin_oidc");
        auth.setEnabled(true);
        auth.setSecurityLevel(5);
        return auth;
    }
}
