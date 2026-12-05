package com.example.logindemo.controller;

import com.example.logindemo.config.AppProperties;
import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.model.EnterpriseAuth;
import com.example.logindemo.plugin.AuthenticationPlugin;
import com.example.logindemo.plugin.AuthResult;
import com.example.logindemo.plugin.PluginRegistry;
import com.example.logindemo.plugin.RedirectAuthenticationPlugin;
import com.example.logindemo.plugin.RedirectCallbackRequest;
import com.example.logindemo.repository.EnterpriseAuthRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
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

    private EnterpriseAuthRepository enterpriseAuthRepository;
    private PluginRegistry pluginRegistry;
    private RedirectAuthenticationPlugin redirectPlugin;
    private AppProperties properties;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        enterpriseAuthRepository = mock(EnterpriseAuthRepository.class);
        pluginRegistry = mock(PluginRegistry.class);
        redirectPlugin = mock(RedirectAuthenticationPlugin.class);
        properties = new AppProperties();
        properties.setFrontendBaseUrl("http://localhost:9001/frontend/login/");
        when(enterpriseAuthRepository.findByEnterpriseAuthId("oidc")).thenReturn(Optional.of(enterpriseAuth()));
        when(pluginRegistry.findByAuthenticationPluginId("system_plugin_oidc"))
                .thenReturn(Optional.of(redirectPlugin));
        when(redirectPlugin.callbackCookieName()).thenReturn("oidc_state");
        mockMvc = MockMvcBuilders.standaloneSetup(
                new RedirectCallbackController(enterpriseAuthRepository, pluginRegistry, properties)).build();
    }

    @Test
    void dispatchesGetCallbackAndClearsProtocolCookie() throws Exception {
        when(redirectPlugin.handleCallback(any(RedirectCallbackRequest.class)))
                .thenReturn(AuthResult.success("admin", "usr_admin_001", "Administrator", "trace-1", "login-1"));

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
        when(redirectPlugin.handleCallback(any(RedirectCallbackRequest.class)))
                .thenReturn(AuthResult.success("admin", "usr_admin_001", "Administrator", "trace-1", "login-1"));

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/oidc/callback")
                        .param("SAMLResponse", "response-1")
                        .param("RelayState", "state-1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location",
                        "http://localhost:9001/frontend/login/#/auth/callback?loginStateId=login-1&traceId=trace-1"));

        verify(redirectPlugin).handleCallback(any(RedirectCallbackRequest.class));
    }

    @Test
    void redirectsUnknownAuthenticationSourceWithoutCallingPlugin() throws Exception {
        when(enterpriseAuthRepository.findByEnterpriseAuthId("missing")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/bff/v2.0/public/authenticate/missing/callback")
                        .param("state", "state-1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location",
                        "http://localhost:9001/frontend/login/#/auth/callback?error=AUTH_SOURCE_NOT_FOUND"));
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
        when(redirectPlugin.handleCallback(any(RedirectCallbackRequest.class)))
                .thenThrow(new BusinessException(ErrorCode.OIDC_INVALID_STATE));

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

    private EnterpriseAuth enterpriseAuth() {
        EnterpriseAuth auth = new EnterpriseAuth();
        auth.setEnterpriseAuthUuid("auth_uuid_oidc");
        auth.setEnterpriseAuthId("oidc");
        auth.setAuthenticationPluginId("system_plugin_oidc");
        auth.setEnabled(true);
        auth.setSecurityLevel(5);
        return auth;
    }
}
