package com.cu.sso.server.service.impl;

import com.cu.sso.plugin.core.CredentialAuthenticationPlugin;
import com.cu.sso.plugin.core.RedirectAuthenticationPlugin;
import com.cu.sso.plugin.core.VerificationCodeAuthenticationPlugin;
import com.cu.sso.plugin.core.model.AuthCredential;
import com.cu.sso.plugin.core.model.AuthCredentialRequest;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.PluginErrorCode;
import com.cu.sso.plugin.core.model.RedirectCallbackRequest;
import com.cu.sso.plugin.core.model.VerificationCodeRequest;
import com.cu.sso.core.cache.CacheEntry;
import com.cu.sso.core.cache.CacheException;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.ErrorCode;
import com.cu.sso.server.model.AuthTrace;
import com.cu.sso.server.model.AuthenticationPluginInstance;
import com.cu.sso.server.model.TraceStatus;
import com.cu.sso.server.store.AuthTraceStore;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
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

    private final AuthTraceStore traceStore = mock(AuthTraceStore.class);
    private final AuthenticationCompletionService service =
            new AuthenticationCompletionService(traceStore);
    private final RedirectAuthenticationPlugin redirectPlugin = mock(RedirectAuthenticationPlugin.class);
    private final CredentialAuthenticationPlugin credentialPlugin =
            mock(CredentialAuthenticationPlugin.class);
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
        verifyNoInteractions(traceStore);
    }

    @Test
    void rejectsConsumedTraceWithoutExchangingToken() {
        when(redirectPlugin.authenticationPluginId()).thenReturn("system_plugin_oidc");
        when(redirectPlugin.resolveTraceId(any(RedirectCallbackRequest.class)))
                .thenReturn(Optional.of("trace-1"));
        AuthTrace consumed = trace();
        consumed.setStatus(TraceStatus.CONSUMED);
        when(traceStore.findById("trace-1")).thenReturn(Optional.of(entry(consumed)));

        assertThatThrownBy(() -> service.completeRedirect(redirectPlugin, auth(),
                Map.of("state", "state-1"), Map.of())).isInstanceOf(BusinessException.class);
        // 已消费的轨迹不会再进入协议求值，也就不会向 IdP 交换令牌。
        verify(redirectPlugin, never()).evaluateCallback(any(), any());
        verify(traceStore, never()).replace(any(), anyString());
    }

    @Test
    void rejectsExpiredTrace() {
        when(redirectPlugin.authenticationPluginId()).thenReturn("system_plugin_oidc");
        when(redirectPlugin.resolveTraceId(any(RedirectCallbackRequest.class)))
                .thenReturn(Optional.of("trace-1"));
        AuthTrace expired = trace();
        expired.setExpiresAt(Instant.now().getEpochSecond() - 1);
        when(traceStore.findById("trace-1")).thenReturn(Optional.of(entry(expired)));

        assertThatThrownBy(() -> service.completeRedirect(redirectPlugin, auth(),
                Map.of("state", "state-1"), Map.of())).isInstanceOf(BusinessException.class);
        verify(redirectPlugin, never()).evaluateCallback(any(), any());
    }

    @Test
    void rejectsTraceOwnedByAnotherPlugin() {
        stubResolvableTrace();
        AuthTrace other = trace();
        other.setAuthenticationPluginId("system_plugin_other");
        when(traceStore.findById("trace-1")).thenReturn(Optional.of(entry(other)));

        assertThatThrownBy(() -> service.completeRedirect(redirectPlugin, auth(),
                Map.of("state", "state-1"), Map.of())).isInstanceOf(BusinessException.class);
        verify(redirectPlugin, never()).evaluateCallback(any(), any());
    }

    @Test
    void rejectsTraceOwnedByAnotherAuthenticationPluginInstanceView() {
        stubResolvableTrace();
        AuthTrace other = trace();
        other.setAuthenticationPluginInstanceId("oidc_b");
        when(traceStore.findById("trace-1")).thenReturn(Optional.of(entry(other)));

        assertThatThrownBy(() -> service.completeRedirect(redirectPlugin, auth(),
                Map.of("state", "state-1"), Map.of())).isInstanceOf(BusinessException.class);
        verify(redirectPlugin, never()).evaluateCallback(any(), any());
    }

    @Test
    void writesProtocolSubjectAndFlowIdentifiersIntoTrace() {
        stubResolvableTrace();
        when(redirectPlugin.evaluateCallback(any(RedirectCallbackRequest.class), any()))
                .thenReturn(principalResult());
        when(traceStore.replace(any(), anyString())).thenReturn(true);
        when(traceStore.findById("trace-1")).thenReturn(Optional.of(entry(trace())));

        AuthResult result = service.completeRedirect(redirectPlugin, auth(),
                Map.of("state", "state-1"), Map.of());

        assertThat(result.getTraceId()).isEqualTo("trace-1");
        assertThat(result.getLoginStateId()).isEqualTo("login-1");
        verify(traceStore).replace(argThat(trace ->
                "admin".equals(trace.getUsername())
                        && Long.valueOf(1L).equals(trace.getUserId())
                        && "Administrator".equals(trace.getDisplayName())
                        && "subject-admin".equals(trace.getOpenId())
                        && trace.isAuthSuccess()
                        && trace.getStatus() == TraceStatus.AUTHENTICATED), anyString());
    }

    @Test
    void completeCredentialRejectsTraceOwnedByAnotherSource() {
        when(credentialPlugin.authenticationPluginId()).thenReturn("system_plugin_password");
        AuthTrace other = trace();
        other.setAuthenticationPluginId("system_plugin_oidc");
        other.setAuthenticationPluginInstanceId("oidc");
        when(traceStore.findById("trace-1")).thenReturn(Optional.of(entry(other)));

        assertThatThrownBy(() -> service.completeCredential(credentialPlugin, auth(),
                "trace-1", AuthCredential.password("admin", "admin123")))
                .isInstanceOf(BusinessException.class);
        verify(credentialPlugin, never()).authenticate(any(AuthCredentialRequest.class), any());
    }

    @Test
    void completeCredentialRecordsAuthenticatedResult() {
        when(credentialPlugin.authenticationPluginId()).thenReturn("system_plugin_password");
        when(traceStore.findById("trace-1")).thenReturn(Optional.of(entry(passwordTrace())));
        when(credentialPlugin.authenticate(any(AuthCredentialRequest.class), any()))
                .thenReturn(AuthResult.success("admin", 1L, "E0001", "Administrator"));
        when(traceStore.replace(any(), anyString())).thenReturn(true);

        AuthResult result = service.completeCredential(credentialPlugin, passwordAuth(),
                "trace-1", AuthCredential.password("admin", "admin123"));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getLoginStateId()).isEqualTo("login-1");
        verify(credentialPlugin).authenticate(any(AuthCredentialRequest.class), any());
        verify(traceStore).replace(argThat(trace ->
                "admin".equals(trace.getUsername())
                        && Long.valueOf(1L).equals(trace.getUserId())
                        && "Administrator".equals(trace.getDisplayName())
                        && trace.getOpenId() == null
                        && trace.isAuthSuccess()), anyString());
    }

    @Test
    void verificationCodeSendValidatesTraceWithoutRecordingIdentity() {
        when(verificationCodePlugin.authenticationPluginId()).thenReturn("system_plugin_email_code");
        when(traceStore.findById("trace-1")).thenReturn(Optional.of(entry(emailTrace())));
        when(verificationCodePlugin.sendCode(any(VerificationCodeRequest.class), any())).thenReturn(60);

        int resendAfterSeconds = service.requestVerificationCode(
                verificationCodePlugin, emailAuth(), "trace-1", "user@example.com");

        assertThat(resendAfterSeconds).isEqualTo(60);
        verify(verificationCodePlugin).sendCode(
                org.mockito.ArgumentMatchers.argThat(request ->
                        "user@example.com".equals(request.getDestination()) && request.getCode() == null),
                any());
        verify(traceStore, never()).replace(any(), anyString());

    }

    @Test
    void completeCredentialFailureDoesNotRecordIdentity() {
        when(credentialPlugin.authenticationPluginId()).thenReturn("system_plugin_password");
        when(traceStore.findById("trace-1")).thenReturn(Optional.of(entry(passwordTrace())));
        when(credentialPlugin.authenticate(any(AuthCredentialRequest.class), any()))
                .thenReturn(AuthResult.failure(PluginErrorCode.VERIFICATION_CODE_INVALID, "Invalid code"));

        AuthResult result = service.completeCredential(credentialPlugin, passwordAuth(),
                "trace-1", AuthCredential.password("admin", "admin123"));

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorCode()).isEqualTo("VERIFICATION_CODE_INVALID");
        verify(traceStore, never()).replace(any(), anyString());
    }

    @Test
    void pluginContextConsumeFailureLeavesTracePendingForRetry() {
        stubResolvableTrace();
        when(redirectPlugin.evaluateCallback(any(RedirectCallbackRequest.class), any()))
                .thenThrow(new CacheException("cache unavailable"));

        assertThatThrownBy(() -> service.completeRedirect(redirectPlugin, auth(),
                Map.of("state", "state-1"), Map.of()))
                .isInstanceOf(CacheException.class);

        // 插件状态删除失败时轨迹仍为 PENDING；重放权威是宿主轨迹，用户可重新回调。
        verify(traceStore, never()).replace(any(), anyString());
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
        assertThat(AuthenticationCompletionService.resolveErrorCode("INVALID_CREDENTIAL"))
                .isEqualTo(ErrorCode.INVALID_CREDENTIAL);
        assertThat(AuthenticationCompletionService.resolveErrorCode("UNKNOWN_SMS_CODE"))
                .isEqualTo(ErrorCode.AUTHENTICATION_FAILED);
    }

    private void stubResolvableTrace() {
        when(redirectPlugin.authenticationPluginId()).thenReturn("system_plugin_oidc");
        when(redirectPlugin.resolveTraceId(any(RedirectCallbackRequest.class)))
                .thenReturn(Optional.of("trace-1"));
        when(traceStore.findById("trace-1")).thenReturn(Optional.of(entry(trace())));
    }

    private AuthResult principalResult() {
        AuthResult result = AuthResult.success("admin", 1L, "E0001", "Administrator");
        result.setExternalSubject("subject-admin");
        return result;
    }

    private CacheEntry<AuthTrace> entry(AuthTrace trace) {
        return new CacheEntry<>(trace, "rev");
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
