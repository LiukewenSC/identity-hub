package com.example.logindemo.controller;

import com.example.logindemo.config.AppProperties;
import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.plugin.AuthResult;
import com.example.logindemo.plugin.RedirectCallbackRequest;
import com.example.logindemo.plugin.impl.OidcPlugin;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证 OIDC 回调的浏览器绑定、错误跳转与会话 Cookie 隔离。
 *
 * @author kewen
 * @since 2026-12-05
 */
class OidcCallbackControllerTest {

    private OidcPlugin oidcPlugin;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        oidcPlugin = mock(OidcPlugin.class);
        AppProperties properties = new AppProperties();
        properties.getOidc().setFrontendBaseUrl("http://localhost:9001/frontend/login/");
        mockMvc = MockMvcBuilders.standaloneSetup(new OidcCallbackController(oidcPlugin, properties)).build();
    }

    @Test
    void redirectsToFrontendCallbackWithoutSessionCookie() throws Exception {
        when(oidcPlugin.handleCallback(any(RedirectCallbackRequest.class)))
                .thenReturn(AuthResult.success("admin", "usr_admin_001", "Administrator",
                        "trace-1", "login-1"));

        mockMvc.perform(get("/api/bff/v2.0/public/authenticate/oidc/callback")
                        .cookie(new Cookie("oidc_state", "state-1"))
                        .param("code", "code-1")
                        .param("state", "state-1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location",
                        "http://localhost:9001/frontend/login/#/auth/callback?loginStateId=login-1&traceId=trace-1"))
                .andExpect(result -> assertThat(result.getResponse().getHeaders("Set-Cookie"))
                        .noneMatch(value -> value.startsWith("idaas_login_session=")));
    }

    @Test
    void rejectsCallbackWhenStateCookieDoesNotMatch() throws Exception {
        mockMvc.perform(get("/api/bff/v2.0/public/authenticate/oidc/callback")
                        .cookie(new Cookie("oidc_state", "other-state"))
                        .param("code", "code-1")
                        .param("state", "state-1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location",
                        "http://localhost:9001/frontend/login/#/auth/callback?error=OIDC_INVALID_STATE"));
        org.mockito.Mockito.verifyNoInteractions(oidcPlugin);
    }

    @Test
    void redirectsBusinessFailureWithoutLeakingDetails() throws Exception {
        when(oidcPlugin.handleCallback(any(RedirectCallbackRequest.class)))
                .thenThrow(new BusinessException(ErrorCode.OIDC_INVALID_STATE));

        mockMvc.perform(get("/api/bff/v2.0/public/authenticate/oidc/callback")
                        .cookie(new Cookie("oidc_state", "state-1"))
                        .param("code", "code-1")
                        .param("state", "state-1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location",
                        "http://localhost:9001/frontend/login/#/auth/callback?error=OIDC_INVALID_STATE"))
                .andExpect(result -> assertThat(result.getResponse().getHeaders("Set-Cookie"))
                        .noneMatch(value -> value.startsWith("idaas_login_session=")));
    }
}
