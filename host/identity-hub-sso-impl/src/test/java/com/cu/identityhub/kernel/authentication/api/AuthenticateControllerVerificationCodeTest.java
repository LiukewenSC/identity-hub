package com.cu.identityhub.kernel.authentication.api;

import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;

import com.cu.identityhub.plugin.authentication.core.AuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.PluginRegistry;
import com.cu.identityhub.plugin.authentication.core.VerificationCodeAuthenticationPlugin;
import com.cu.identityhub.kernel.authentication.domain.AuthTrace;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.kernel.authentication.domain.TraceStatus;
import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.host.authentication.AuthenticationSourceQueryService;
import com.cu.identityhub.kernel.authentication.store.AuthTraceStore;
import com.cu.identityhub.kernel.authentication.service.AuthenticationCompletionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证验证码发送端点：实例/插件类型校验、发送不消费轨迹与轨迹失效拒绝。
 *
 * @author kewen
 * @since 2026-12-07
 */
class AuthenticateControllerVerificationCodeTest {

    private AuthenticationSourceQueryService instanceRepository;
    private PluginRegistry pluginRegistry;
    private AuthTraceStore traceStore;
    private VerificationCodeAuthenticationPlugin emailPlugin;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        instanceRepository = mock(AuthenticationSourceQueryService.class);
        pluginRegistry = mock(PluginRegistry.class);
        traceStore = mock(AuthTraceStore.class);
        emailPlugin = mock(VerificationCodeAuthenticationPlugin.class);

        when(instanceRepository.findByIdIncludingDisabled("email-code"))
                .thenReturn(Optional.of(instance()));
        when(pluginRegistry.findByAuthenticationPluginId("system_plugin_email_code"))
                .thenReturn(Optional.of(emailPlugin));
        when(emailPlugin.authenticationPluginId()).thenReturn("system_plugin_email_code");

        mockMvc = MockMvcBuilders.standaloneSetup(new AuthenticateController(
                        pluginRegistry, instanceRepository,
                        new AuthenticationCompletionService(traceStore, mock(com.cu.identityhub.host.userdirectory.LoginFailureService.class)),
                        command -> { }))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void sendsCodeWithoutConsumingTrace() throws Exception {
        when(traceStore.findById("trace-1")).thenReturn(Optional.of(entry(trace())));
        when(emailPlugin.sendCode(any(), any())).thenReturn(60);

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/email-code/send_verification_code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"traceId\":\"trace-1\",\"destination\":\"user@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.resendAfterSeconds").value(60));

        verify(emailPlugin).sendCode(any(), any());
        verify(traceStore, never()).replace(any(), anyString());
    }

    @Test
    void rejectsExpiredTraceBeforeSending() throws Exception {
        when(traceStore.findById("trace-1")).thenReturn(Optional.empty());

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/email-code/send_verification_code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"traceId\":\"trace-1\",\"destination\":\"user@example.com\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("LOGIN_TRACE_ID_EXPIRED"));

        verify(emailPlugin, never()).sendCode(any(), any());
    }

    @Test
    void rejectsPluginTypeMismatch() throws Exception {
        AuthenticationPlugin passwordPlugin = mock(AuthenticationPlugin.class);
        when(pluginRegistry.findByAuthenticationPluginId("system_plugin_email_code"))
                .thenReturn(Optional.of(passwordPlugin));

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/email-code/send_verification_code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"traceId\":\"trace-1\",\"destination\":\"user@example.com\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PLUGIN_TYPE_MISMATCH"));
    }

    @Test
    void rejectsUnknownPlugin() throws Exception {
        when(pluginRegistry.findByAuthenticationPluginId("system_plugin_email_code"))
                .thenReturn(Optional.empty());

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/email-code/send_verification_code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"traceId\":\"trace-1\",\"destination\":\"user@example.com\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PLUGIN_NOT_FOUND"));
    }

    @Test
    void rejectsDisabledInstance() throws Exception {
        AuthenticationPluginInstanceBo disabled = instance();
        disabled.setEnabled(false);
        when(instanceRepository.findByIdIncludingDisabled("email-code"))
                .thenReturn(Optional.of(disabled));

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/email-code/send_verification_code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"traceId\":\"trace-1\",\"destination\":\"user@example.com\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_PLUGIN_INSTANCE_DISABLED"));
    }

    private CacheEntry<AuthTrace> entry(AuthTrace trace) {
        return new CacheEntry<>(trace, "rev");
    }

    private AuthTrace trace() {
        AuthTrace trace = new AuthTrace();
        trace.setTraceId("trace-1");
        trace.setAuthenticationPluginId("system_plugin_email_code");
        trace.setAuthenticationPluginInstanceId("email-code");
        trace.setLoginStateId("login-1");
        trace.setStatus(TraceStatus.PENDING);
        trace.setCreatedAt(1L);
        trace.setExpiresAt(4102444800L);
        return trace;
    }

    private AuthenticationPluginInstanceBo instance() {
        AuthenticationPluginInstanceBo auth = new AuthenticationPluginInstanceBo();
        auth.setAuthenticationPluginInstanceId("email-code");
        auth.setAuthenticationPluginId("system_plugin_email_code");
        auth.setEnabled(true);
        auth.setSecurityLevel(5);
        return auth;
    }
}
