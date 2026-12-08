package com.cu.sso.server.controller;

import com.cu.sso.plugin.core.AuthenticationPlugin;
import com.cu.sso.plugin.core.PluginRegistry;
import com.cu.sso.plugin.core.VerificationCodeAuthenticationPlugin;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.PluginErrorCode;
import com.cu.sso.server.model.AuthTrace;
import com.cu.sso.server.model.AuthenticationPluginInstance;
import com.cu.sso.server.model.TraceStatus;
import com.cu.sso.server.repository.AuthTraceRepository;
import com.cu.sso.server.repository.AuthenticationPluginInstanceRepository;
import com.cu.sso.server.service.impl.AuthenticationCompletionService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证验证码端点：实例/插件类型校验、发送不消费轨迹、校验成功回填轨迹、
 * 轨迹失效与重放请求被拒绝。
 *
 * @author kewen
 * @since 2026-12-07
 */
class AuthenticateControllerVerificationCodeTest {

    private AuthenticationPluginInstanceRepository instanceRepository;
    private PluginRegistry pluginRegistry;
    private AuthTraceRepository traceRepository;
    private VerificationCodeAuthenticationPlugin emailPlugin;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        instanceRepository = mock(AuthenticationPluginInstanceRepository.class);
        pluginRegistry = mock(PluginRegistry.class);
        traceRepository = mock(AuthTraceRepository.class);
        emailPlugin = mock(VerificationCodeAuthenticationPlugin.class);

        when(instanceRepository.findByAuthenticationPluginInstanceId("email-code"))
                .thenReturn(Optional.of(instance()));
        when(pluginRegistry.findByAuthenticationPluginId("system_plugin_email_code"))
                .thenReturn(Optional.of(emailPlugin));
        when(emailPlugin.authenticationPluginId()).thenReturn("system_plugin_email_code");

        mockMvc = MockMvcBuilders.standaloneSetup(new AuthenticateController(
                        pluginRegistry, instanceRepository,
                        new AuthenticationCompletionService(traceRepository)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void sendsCodeWithoutConsumingTrace() throws Exception {
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(trace()));
        when(emailPlugin.sendCode(any(), any())).thenReturn(60);

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/email-code/send_verification_code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"traceId\":\"trace-1\",\"destination\":\"user@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.resendAfterSeconds").value(60));

        verify(emailPlugin).sendCode(any(), any());
        verify(traceRepository, never()).consumeTrace(any());
        verify(traceRepository, never()).updateAuthResult(any(), any(), any(), any(), any(),
                org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    void rejectsExpiredTraceBeforeSending() throws Exception {
        when(traceRepository.findById("trace-1")).thenReturn(Optional.empty());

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
        AuthenticationPluginInstance disabled = instance();
        disabled.setEnabled(false);
        when(instanceRepository.findByAuthenticationPluginInstanceId("email-code"))
                .thenReturn(Optional.of(disabled));

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/email-code/send_verification_code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"traceId\":\"trace-1\",\"destination\":\"user@example.com\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_PLUGIN_INSTANCE_DISABLED"));
    }

    @Test
    void validatesCodeAndRecordsAuthenticatedTrace() throws Exception {
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(trace()));
        when(emailPlugin.verifyCode(any(), any()))
                .thenReturn(AuthResult.success("admin", "usr_admin_001", "Administrator"));
        when(traceRepository.updateAuthResult("trace-1", "admin", "usr_admin_001",
                "Administrator", null, true)).thenReturn(1);

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/email-code/validate_verification_code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"traceId\":\"trace-1\",\"destination\":\"user@example.com\",\"code\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.traceId").value("trace-1"))
                .andExpect(jsonPath("$.data.loginStateId").value("login-1"));
    }

    @Test
    void returnsPluginFailureWithoutRecordingIdentity() throws Exception {
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(trace()));
        when(emailPlugin.verifyCode(any(), any()))
                .thenReturn(AuthResult.failure(PluginErrorCode.VERIFICATION_CODE_INVALID, "Invalid code"));

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/email-code/validate_verification_code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"traceId\":\"trace-1\",\"destination\":\"user@example.com\",\"code\":\"000000\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("VERIFICATION_CODE_INVALID"));

        verify(traceRepository, never()).updateAuthResult(any(), any(), any(), any(), any(),
                org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    void rejectsConsumedTraceOnReplay() throws Exception {
        AuthTrace consumed = trace();
        consumed.setStatus(TraceStatus.CONSUMED);
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(consumed));

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/email-code/validate_verification_code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"traceId\":\"trace-1\",\"destination\":\"user@example.com\",\"code\":\"123456\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("LOGIN_TRACE_ID_EXPIRED"));

        verify(emailPlugin, never()).verifyCode(any(), any());
    }

    private AuthTrace trace() {
        AuthTrace trace = new AuthTrace();
        trace.setTraceId("trace-1");
        trace.setAuthenticationPluginId("system_plugin_email_code");
        trace.setAuthenticationPluginInstanceId("email-code");
        trace.setAuthenticationPluginInstanceUuid("auth_uuid_email_code");
        trace.setLoginStateId("login-1");
        trace.setStatus(TraceStatus.PENDING);
        trace.setCreatedAt(1L);
        trace.setExpiresAt(4102444800L);
        return trace;
    }

    private AuthenticationPluginInstance instance() {
        AuthenticationPluginInstance auth = new AuthenticationPluginInstance();
        auth.setAuthenticationPluginInstanceUuid("auth_uuid_email_code");
        auth.setAuthenticationPluginInstanceId("email-code");
        auth.setAuthenticationPluginId("system_plugin_email_code");
        auth.setEnabled(true);
        auth.setSecurityLevel(5);
        return auth;
    }
}
