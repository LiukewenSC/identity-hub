package com.cu.identityhub.plugin.authentication.password;

import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.crypto.AsymmetricEncryptionService;
import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.host.AuthenticationFailureRecorder;
import com.cu.identityhub.plugin.authentication.core.host.LocalAccountLookup;
import com.cu.identityhub.plugin.authentication.core.host.PasswordVerifier;
import com.cu.identityhub.plugin.authentication.core.model.AuthCredential;
import com.cu.identityhub.plugin.authentication.core.model.AuthCredentialRequest;
import com.cu.identityhub.plugin.authentication.core.model.AuthRequest;
import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.plugin.authentication.core.model.AuthTraceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthType;
import com.cu.identityhub.plugin.authentication.core.model.LocalAccountView;
import com.cu.identityhub.plugin.authentication.core.model.PasswordVerificationOutcome;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证密码插件经宿主回调完成用户查询、账号状态判断与口令校验结论映射。
 *
 * @author kewen
 * @since 2026-12-05
 */
class PasswordPluginTest {

    private static final long USER_ID = 1L;

    private static final String EMPLOYEE_NO = "E0001";

    private final LocalAccountLookup accountLookup = mock(LocalAccountLookup.class);

    private final PasswordVerifier passwordVerifier = mock(PasswordVerifier.class);

    private final AuthenticationFailureRecorder failureRecorder = mock(AuthenticationFailureRecorder.class);

    private final AsymmetricEncryptionService encryptionService = mock(AsymmetricEncryptionService.class);

    private final PasswordPlugin plugin = new PasswordPlugin(
            accountLookup, passwordVerifier, failureRecorder, encryptionService, new ObjectMapper());

    @Test
    void authenticatesWhenUserIsActiveAndPasswordMatches() {
        when(accountLookup.findByUsername("admin")).thenReturn(Optional.of(account(true, false, false)));
        when(passwordVerifier.verify(USER_ID, "admin123")).thenReturn(PasswordVerificationOutcome.MATCHED);

        AuthResult result = plugin.authenticate(request("admin", "admin123"), traceView());

        assertThat(result.principal().username()).isEqualTo("admin");
        assertThat(result.principal().userId()).isEqualTo(USER_ID);
        assertThat(result.principal().employeeNo()).isEqualTo(EMPLOYEE_NO);
        assertThat(result.principal().displayName()).isEqualTo("Administrator");
    }

    @Test
    void rejectsWrongPassword() {
        when(accountLookup.findByUsername("admin")).thenReturn(Optional.of(account(true, false, false)));
        when(passwordVerifier.verify(USER_ID, "wrong")).thenReturn(PasswordVerificationOutcome.MISMATCHED);

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(request("admin", "wrong"), traceView()));

        assertThat(error.getCode()).isEqualTo("USER_ERROR_PASSWORD");
        assertThat(error.getCategory()).isEqualTo(ErrorCategory.AUTHENTICATION);
        verify(failureRecorder).recordFailure(USER_ID);
    }

    @Test
    void rejectsTemporarilyLockedAccountWithoutVerifying() {
        when(accountLookup.findByUsername("admin"))
                .thenReturn(Optional.of(account(true, false, false, true)));

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(request("admin", "admin123"), traceView()));

        assertThat(error.getCode()).isEqualTo("USER_IS_LOCKED");
        verifyNoInteractions(passwordVerifier);
        verifyNoInteractions(failureRecorder);
    }

    @Test
    void rejectsExpiredPasswordWithExpiredCodeWithoutRecording() {
        when(accountLookup.findByUsername("admin")).thenReturn(Optional.of(account(true, false, false)));
        when(passwordVerifier.verify(USER_ID, "admin123"))
                .thenReturn(PasswordVerificationOutcome.PASSWORD_EXPIRED);

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(request("admin", "admin123"), traceView()));

        assertThat(error.getCode()).isEqualTo("PASSWORD_EXPIRED");
        verifyNoInteractions(failureRecorder);
    }

    @Test
    void rejectsMissingUser() {
        when(accountLookup.findByUsername("missing")).thenReturn(Optional.empty());

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(request("missing", "admin123"), traceView()));

        assertThat(error.getCode()).isEqualTo("USER_NOT_FOUND");
        verifyNoInteractions(passwordVerifier);
    }

    @Test
    void rejectsLockedAccountWithoutReadingCredential() {
        when(accountLookup.findByUsername("admin")).thenReturn(Optional.of(account(true, true, false)));

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(request("admin", "admin123"), traceView()));

        assertThat(error.getCode()).isEqualTo("USER_IS_LOCKED");
        verify(passwordVerifier, never()).verify(USER_ID, "admin123");
    }

    @Test
    void rejectsDisabledAccount() {
        when(accountLookup.findByUsername("admin")).thenReturn(Optional.of(account(false, false, false)));

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(request("admin", "admin123"), traceView()));

        assertThat(error.getCode()).isEqualTo("USER_IS_NOT_ENABLED");
    }

    @Test
    void rejectsArchivedAccount() {
        when(accountLookup.findByUsername("admin")).thenReturn(Optional.of(account(true, false, true)));

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(request("admin", "admin123"), traceView()));

        assertThat(error.getCode()).isEqualTo("USER_IS_ARCHIVED");
    }

    @Test
    void rejectsMissingCredential() {
        when(accountLookup.findByUsername("admin")).thenReturn(Optional.of(account(true, false, false)));
        when(passwordVerifier.verify(USER_ID, "admin123"))
                .thenReturn(PasswordVerificationOutcome.CREDENTIAL_UNAVAILABLE);

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(request("admin", "admin123"), traceView()));

        assertThat(error.getCode()).isEqualTo("USER_CREDENTIAL_DISABLED");
        verifyNoInteractions(failureRecorder);
    }

    @Test
    void rejectsDisabledCredential() {
        when(accountLookup.findByUsername("admin")).thenReturn(Optional.of(account(true, false, false)));
        when(passwordVerifier.verify(USER_ID, "admin123"))
                .thenReturn(PasswordVerificationOutcome.CREDENTIAL_UNAVAILABLE);

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(request("admin", "admin123"), traceView()));

        assertThat(error.getCode()).isEqualTo("USER_CREDENTIAL_DISABLED");
    }

    @Test
    void credentialAuthenticationDecryptsAndVerifiesPassword() {
        when(encryptionService.decryptText("login-credential", "iha1.SM2.login-credential.v1.payload"))
                .thenReturn("{\"traceId\":\"trace-1\",\"username\":\"admin\",\"password\":\"admin123\"}");
        when(accountLookup.findByUsername("admin")).thenReturn(Optional.of(account(true, false, false)));
        when(passwordVerifier.verify(USER_ID, "admin123")).thenReturn(PasswordVerificationOutcome.MATCHED);

        AuthResult result = plugin.authenticate(credentialRequest(
                encryptedCredential("iha1.SM2.login-credential.v1.payload")), traceView());

        assertThat(result.principal().username()).isEqualTo("admin");
        assertThat(result.principal().userId()).isEqualTo(USER_ID);
        verify(encryptionService).decryptText("login-credential", "iha1.SM2.login-credential.v1.payload");
    }

    @Test
    void rejectsPlaintextPasswordCredentialWithoutDecryptingOrLookingUpAccount() {
        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(credentialRequest(AuthCredential.password("admin", "admin123")),
                        traceView()));

        assertThat(error.getCode()).isEqualTo("INVALID_CREDENTIAL");
        verifyNoInteractions(encryptionService, accountLookup, passwordVerifier, failureRecorder);
    }

    @Test
    void rejectsEncryptedCredentialWithExtraFields() {
        AuthCredential credential = new AuthCredential(AuthCredential.TYPE_PASSWORD, Map.of(
                "encryptedCredential", "iha1.SM2.login-credential.v1.payload",
                "username", "admin"));

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(credentialRequest(credential), traceView()));

        assertThat(error.getCode()).isEqualTo("INVALID_CREDENTIAL");
        verifyNoInteractions(encryptionService, accountLookup, passwordVerifier, failureRecorder);
    }

    @Test
    void rejectsWhenDecryptionFailsOrPayloadIsNotJson() {
        when(encryptionService.decryptText("login-credential", "broken"))
                .thenThrow(new CryptoException(CryptoErrors.DECRYPT_FAILED, "ciphertext decryption failed"));
        when(encryptionService.decryptText("login-credential", "not-json")).thenReturn("not-json");

        AuthenticationException thrownError = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(credentialRequest(encryptedCredential("broken")), traceView()));
        AuthenticationException jsonError = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(credentialRequest(encryptedCredential("not-json")), traceView()));

        assertThat(thrownError.getCode()).isEqualTo("INVALID_CREDENTIAL");
        assertThat(jsonError.getCode()).isEqualTo("INVALID_CREDENTIAL");
        assertThat(thrownError.getMessage()).doesNotContain("broken").doesNotContain("decryption");
        verifyNoInteractions(accountLookup, passwordVerifier, failureRecorder);
    }

    @Test
    void rejectsDecryptedCredentialBoundToAnotherTrace() {
        when(encryptionService.decryptText("login-credential", "envelope"))
                .thenReturn("{\"traceId\":\"another-trace\",\"username\":\"admin\",\"password\":\"admin123\"}");

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(credentialRequest(encryptedCredential("envelope")), traceView()));

        assertThat(error.getCode()).isEqualTo("INVALID_CREDENTIAL");
        verifyNoInteractions(accountLookup, passwordVerifier, failureRecorder);
    }

    @Test
    void rejectsDecryptedCredentialMissingFields() {
        when(encryptionService.decryptText("login-credential", "blank"))
                .thenReturn("{\"traceId\":\"trace-1\",\"username\":\" \",\"password\":\"admin123\"}");
        when(encryptionService.decryptText("login-credential", "missing-trace"))
                .thenReturn("{\"username\":\"admin\",\"password\":\"admin123\"}");

        AuthenticationException blankError = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(credentialRequest(encryptedCredential("blank")), traceView()));
        AuthenticationException traceError = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(credentialRequest(encryptedCredential("missing-trace")), traceView()));

        assertThat(blankError.getCode()).isEqualTo("INVALID_CREDENTIAL");
        assertThat(traceError.getCode()).isEqualTo("INVALID_CREDENTIAL");
        verifyNoInteractions(accountLookup, passwordVerifier, failureRecorder);
    }

    @Test
    void rejectsVerificationCodeCredentialTypeInPasswordPlugin() {
        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(credentialRequest(AuthCredential.verificationCode("a@b.com", "123456")),
                        traceView()));

        assertThat(error.getCode()).isEqualTo("INVALID_CREDENTIAL");
        verifyNoInteractions(encryptionService, accountLookup, passwordVerifier, failureRecorder);
    }

    @Test
    void exposesInlineEntryPoint() {
        assertThat(plugin.authenticationPluginId()).isEqualTo(PasswordPlugin.SYSTEM_PLUGIN_PASSWORD);
        assertThat(plugin.authType()).isEqualTo(AuthType.INLINE);
        assertThat(plugin.supportFirstAuth()).isTrue();
        assertThat(plugin.supportSecondAuth()).isFalse();
        assertThat(plugin.buildAuthUrl(instanceView(), "trace-1", null)).isEqualTo(
                "/frontend/login/#/password?traceId=trace-1&authenticationPluginInstanceId=password");
    }

    private LocalAccountView account(boolean enabled, boolean locked, boolean archived) {
        return account(enabled, locked, archived, false);
    }

    private LocalAccountView account(boolean enabled, boolean locked, boolean archived, boolean temporarilyLocked) {
        return new LocalAccountView(USER_ID, EMPLOYEE_NO, "admin", "Administrator",
                "admin@example.com", "13800000001", enabled, locked, archived, temporarilyLocked);
    }

    private AuthenticationPluginInstanceView instanceView() {
        return new AuthenticationPluginInstanceView("password", PasswordPlugin.SYSTEM_PLUGIN_PASSWORD, "Password Login", null);
    }

    private AuthRequest request(String username, String password) {
        return new AuthRequest("trace-1", instanceView(), username, password);
    }

    private AuthCredentialRequest credentialRequest(AuthCredential credential) {
        return new AuthCredentialRequest("trace-1", instanceView(), credential);
    }

    private AuthCredential encryptedCredential(String envelope) {
        return new AuthCredential(AuthCredential.TYPE_PASSWORD, Map.of("encryptedCredential", envelope));
    }

    private AuthTraceView traceView() {
        return new AuthTraceView("trace-1", "login-1", "password",
                null, 0L, Long.MAX_VALUE);
    }
}
