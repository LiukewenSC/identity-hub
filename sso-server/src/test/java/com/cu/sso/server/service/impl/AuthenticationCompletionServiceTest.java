package com.cu.sso.server.service.impl;

import com.cu.sso.plugin.core.InlineAuthenticationPlugin;
import com.cu.sso.plugin.core.RedirectAuthenticationPlugin;
import com.cu.sso.plugin.core.VerificationCodeAuthenticationPlugin;
import com.cu.sso.plugin.core.model.AuthRequest;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.PluginErrorCode;
import com.cu.sso.plugin.core.model.RedirectCallbackRequest;
import com.cu.sso.plugin.core.model.VerificationCodeRequest;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.ErrorCode;
import com.cu.sso.server.model.AuthTrace;
import com.cu.sso.server.model.AuthenticationPluginInstance;
import com.cu.sso.server.model.TraceStatus;
import com.cu.sso.server.repository.AuthTraceRepository;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证认证轨迹的核验与回填全部收在宿主一侧：插件拿不到轨迹写入口，
 * 归属不符或状态不符的轨迹在插件被调用之前就被拒绝。
 *
 * @author kewen
 * @since 2026-12-06
 */
class AuthenticationCompletionServiceTest {

    private static final long FUTURE = 4102444800L;

    private final AuthTraceRepository traceRepository = mock(AuthTraceRepository.class);
    private final AuthenticationCompletionService service =
            new AuthenticationCompletionService(traceRepository);
    private final RedirectAuthenticationPlugin redirectPlugin = mock(RedirectAuthenticationPlugin.class);
    private final InlineAuthenticationPlugin inlinePlugin = mock(InlineAuthenticationPlugin.class);
    private final VerificationCodeAuthenticationPlugin verificationCodePlugin =
            mock(VerificationCodeAuthenticationPlugin.class);

    @Test
    void rejectsUnresolvableTraceBeforeEvaluatingProtocol() {
        when(redirectPlugin.resolveTraceId(any(RedirectCallbackRequest.class)))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.completeRedirect(redirectPlugin, auth(),
                Map.of("state", "state-1"), Map.of())).isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ErrorCode.LOGIN_TRACE_ID_EXPIRED.getCode());
        // 解析阶段允许调用插件，但协议求值与令牌交换必须在轨迹核验通过后才发生。
        verify(redirectPlugin, never()).evaluateCallback(any(), any());
        verifyNoInteractions(traceRepository);
    }

    @Test
    void rejectsConsumedTraceWithoutExchangingToken() {
        when(redirectPlugin.authenticationPluginId()).thenReturn("system_plugin_oidc");
        when(redirectPlugin.resolveTraceId(any(RedirectCallbackRequest.class)))
                .thenReturn(Optional.of("trace-1"));
        AuthTrace consumed = trace();
        consumed.setStatus(TraceStatus.CONSUMED);
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(consumed));

        assertThatThrownBy(() -> service.completeRedirect(redirectPlugin, auth(),
                Map.of("state", "state-1"), Map.of())).isInstanceOf(BusinessException.class);
        // 已消费的轨迹不会再进入协议求值，也就不会向 IdP 交换令牌。
        verify(redirectPlugin, never()).evaluateCallback(any(), any());
        verify(traceRepository, never()).updateAuthResult(any(), any(), any(), any(), any(),
                org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    void rejectsExpiredTrace() {
        when(redirectPlugin.authenticationPluginId()).thenReturn("system_plugin_oidc");
        when(redirectPlugin.resolveTraceId(any(RedirectCallbackRequest.class)))
                .thenReturn(Optional.of("trace-1"));
        AuthTrace expired = trace();
        expired.setExpiresAt(Instant.now().getEpochSecond() - 1);
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> service.completeRedirect(redirectPlugin, auth(),
                Map.of("state", "state-1"), Map.of())).isInstanceOf(BusinessException.class);
        verify(redirectPlugin, never()).evaluateCallback(any(), any());
    }

    @Test
    void rejectsTraceOwnedByAnotherPlugin() {
        stubResolvableTrace();
        AuthTrace other = trace();
        other.setAuthenticationPluginId("system_plugin_other");
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> service.completeRedirect(redirectPlugin, auth(),
                Map.of("state", "state-1"), Map.of())).isInstanceOf(BusinessException.class);
        verify(redirectPlugin, never()).evaluateCallback(any(), any());
    }

    @Test
    void rejectsTraceOwnedByAnotherAuthenticationPluginInstanceView() {
        stubResolvableTrace();
        AuthTrace other = trace();
        other.setAuthenticationPluginInstanceId("oidc_b");
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> service.completeRedirect(redirectPlugin, auth(),
                Map.of("state", "state-1"), Map.of())).isInstanceOf(BusinessException.class);
        verify(redirectPlugin, never()).evaluateCallback(any(), any());
    }

    @Test
    void writesProtocolSubjectAndFlowIdentifiersIntoTrace() {
        stubResolvableTrace();
        when(redirectPlugin.evaluateCallback(any(RedirectCallbackRequest.class), any()))
                .thenReturn(principalResult());
        when(traceRepository.updateAuthResult("trace-1", "admin", "usr_admin_001",
                "Administrator", "subject-admin", true)).thenReturn(1);
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(trace()));

        AuthResult result = service.completeRedirect(redirectPlugin, auth(),
                Map.of("state", "state-1"), Map.of());

        assertThat(result.getTraceId()).isEqualTo("trace-1");
        assertThat(result.getLoginStateId()).isEqualTo("login-1");
        verify(traceRepository).updateAuthResult("trace-1", "admin", "usr_admin_001",
                "Administrator", "subject-admin", true);
    }

    @Test
    void inlinePathRejectsTraceOwnedByAnotherSource() {
        when(inlinePlugin.authenticationPluginId()).thenReturn("system_plugin_password");
        AuthTrace other = trace();
        other.setAuthenticationPluginId("system_plugin_oidc");
        other.setAuthenticationPluginInstanceId("oidc");
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> service.completeInline(inlinePlugin, auth(),
                new AuthRequest("trace-1", null, "admin", "admin123", null)))
                .isInstanceOf(BusinessException.class);
        verify(inlinePlugin, never()).authenticate(any(), any());
    }

    @Test
    void inlinePathRecordsAuthenticatedResult() {
        when(inlinePlugin.authenticationPluginId()).thenReturn("system_plugin_password");
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(passwordTrace()));
        when(inlinePlugin.authenticate(any(AuthRequest.class), any()))
                .thenReturn(AuthResult.success("admin", "usr_admin_001", "Administrator"));
        when(traceRepository.updateAuthResult("trace-1", "admin", "usr_admin_001",
                "Administrator", null, true)).thenReturn(1);
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(passwordTrace()));

        AuthResult result = service.completeInline(inlinePlugin, passwordAuth(),
                new AuthRequest("trace-1", null, "admin", "admin123", null));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getLoginStateId()).isEqualTo("login-1");
    }

    @Test
    void verificationCodeSendValidatesTraceWithoutRecordingIdentity() {
        when(verificationCodePlugin.authenticationPluginId()).thenReturn("system_plugin_email_code");
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(emailTrace()));
        when(verificationCodePlugin.sendCode(any(VerificationCodeRequest.class), any())).thenReturn(60);

        int resendAfterSeconds = service.requestVerificationCode(
                verificationCodePlugin, emailAuth(), "trace-1", "user@example.com");

        assertThat(resendAfterSeconds).isEqualTo(60);
        verify(verificationCodePlugin).sendCode(
                org.mockito.ArgumentMatchers.argThat(request ->
                        "user@example.com".equals(request.getDestination()) && request.getCode() == null),
                any());
        verify(traceRepository, never()).updateAuthResult(any(), any(), any(), any(), any(),
                org.mockito.ArgumentMatchers.anyBoolean());
        verify(traceRepository, never()).consumeTrace(any());
    }

    @Test
    void verificationCodeVerifyRecordsAuthenticatedResult() {
        when(verificationCodePlugin.authenticationPluginId()).thenReturn("system_plugin_email_code");
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(emailTrace()));
        when(verificationCodePlugin.verifyCode(any(VerificationCodeRequest.class), any()))
                .thenReturn(AuthResult.success("admin", "usr_admin_001", "Administrator"));
        when(traceRepository.updateAuthResult("trace-1", "admin", "usr_admin_001",
                "Administrator", null, true)).thenReturn(1);

        AuthResult result = service.completeVerificationCode(
                verificationCodePlugin, emailAuth(), "trace-1", "user@example.com", "123456");

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getTraceId()).isEqualTo("trace-1");
        assertThat(result.getLoginStateId()).isEqualTo("login-1");
        verify(traceRepository).updateAuthResult("trace-1", "admin", "usr_admin_001",
                "Administrator", null, true);
    }

    @Test
    void verificationCodeVerifyFailureDoesNotRecordIdentity() {
        when(verificationCodePlugin.authenticationPluginId()).thenReturn("system_plugin_email_code");
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(emailTrace()));
        when(verificationCodePlugin.verifyCode(any(VerificationCodeRequest.class), any()))
                .thenReturn(AuthResult.failure(PluginErrorCode.VERIFICATION_CODE_INVALID, "Invalid code"));

        AuthResult result = service.completeVerificationCode(
                verificationCodePlugin, emailAuth(), "trace-1", "user@example.com", "000000");

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorCode()).isEqualTo("VERIFICATION_CODE_INVALID");
        verify(traceRepository, never()).updateAuthResult(any(), any(), any(), any(), any(),
                org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    void mapsVerificationCodeWireCodesToHostErrorCodes() {
        assertThat(AuthenticationCompletionService.resolveErrorCode("VERIFICATION_CODE_INVALID"))
                .isEqualTo(ErrorCode.VERIFICATION_CODE_INVALID);
        assertThat(AuthenticationCompletionService.resolveErrorCode("VERIFICATION_CODE_EXPIRED"))
                .isEqualTo(ErrorCode.VERIFICATION_CODE_EXPIRED);
        assertThat(AuthenticationCompletionService.resolveErrorCode("VERIFICATION_CODE_ATTEMPTS_EXCEEDED"))
                .isEqualTo(ErrorCode.VERIFICATION_CODE_ATTEMPTS_EXCEEDED);
        assertThat(AuthenticationCompletionService.resolveErrorCode("VERIFICATION_CODE_RESEND_TOO_SOON"))
                .isEqualTo(ErrorCode.VERIFICATION_CODE_RESEND_TOO_SOON);
        assertThat(AuthenticationCompletionService.resolveErrorCode("EMAIL_SEND_FAILED"))
                .isEqualTo(ErrorCode.EMAIL_SEND_FAILED);
        assertThat(AuthenticationCompletionService.resolveErrorCode("INVALID_EMAIL_ADDRESS"))
                .isEqualTo(ErrorCode.INVALID_EMAIL_ADDRESS);
        assertThat(AuthenticationCompletionService.resolveErrorCode("INVALID_PHONE_NUMBER"))
                .isEqualTo(ErrorCode.INVALID_PHONE_NUMBER);
        assertThat(AuthenticationCompletionService.resolveErrorCode("SMS_SEND_FAILED"))
                .isEqualTo(ErrorCode.SMS_SEND_FAILED);
        assertThat(AuthenticationCompletionService.resolveErrorCode("SMS_SEND_LIMIT_EXCEEDED"))
                .isEqualTo(ErrorCode.SMS_SEND_LIMIT_EXCEEDED);
        assertThat(AuthenticationCompletionService.resolveErrorCode("UNKNOWN_SMS_CODE"))
                .isEqualTo(ErrorCode.AUTHENTICATION_FAILED);
    }

    private void stubResolvableTrace() {
        when(redirectPlugin.authenticationPluginId()).thenReturn("system_plugin_oidc");
        when(redirectPlugin.resolveTraceId(any(RedirectCallbackRequest.class)))
                .thenReturn(Optional.of("trace-1"));
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(trace()));
    }

    private AuthResult principalResult() {
        AuthResult result = AuthResult.success("admin", "usr_admin_001", "Administrator");
        result.setExternalSubject("subject-admin");
        return result;
    }

    private AuthTrace trace() {
        AuthTrace trace = new AuthTrace();
        trace.setTraceId("trace-1");
        trace.setAuthenticationPluginId("system_plugin_oidc");
        trace.setAuthenticationPluginInstanceId("oidc");
        trace.setAuthenticationPluginInstanceUuid("auth_uuid_oidc");
        trace.setLoginStateId("login-1");
        trace.setStatus(TraceStatus.PENDING);
        trace.setCreatedAt(1L);
        trace.setExpiresAt(FUTURE);
        return trace;
    }

    private AuthTrace passwordTrace() {
        AuthTrace trace = trace();
        trace.setAuthenticationPluginId("system_plugin_password");
        trace.setAuthenticationPluginInstanceId("password");
        trace.setAuthenticationPluginInstanceUuid("auth_uuid_password");
        return trace;
    }

    private AuthTrace emailTrace() {
        AuthTrace trace = trace();
        trace.setAuthenticationPluginId("system_plugin_email_code");
        trace.setAuthenticationPluginInstanceId("email-code");
        trace.setAuthenticationPluginInstanceUuid("auth_uuid_email_code");
        return trace;
    }

    private AuthenticationPluginInstance auth() {
        return auth("oidc", "system_plugin_oidc", "auth_uuid_oidc");
    }

    private AuthenticationPluginInstance passwordAuth() {
        return auth("password", "system_plugin_password", "auth_uuid_password");
    }

    private AuthenticationPluginInstance emailAuth() {
        return auth("email-code", "system_plugin_email_code", "auth_uuid_email_code");
    }

    private AuthenticationPluginInstance auth(String authenticationPluginInstanceId, String pluginId, String uuid) {
        AuthenticationPluginInstance auth = new AuthenticationPluginInstance();
        auth.setAuthenticationPluginInstanceId(authenticationPluginInstanceId);
        auth.setAuthenticationPluginId(pluginId);
        auth.setAuthenticationPluginInstanceUuid(uuid);
        auth.setEnabled(true);
        return auth;
    }
}
