package com.cu.identityhub.plugin.authentication.core;

import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.model.AuthCredential;
import com.cu.identityhub.plugin.authentication.core.model.AuthCredentialRequest;
import com.cu.identityhub.plugin.authentication.core.model.AuthRequest;
import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.plugin.authentication.core.model.AuthTraceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import com.cu.identityhub.plugin.authentication.core.model.SendVerificationCodeRequest;
import com.cu.identityhub.plugin.authentication.core.model.VerifyVerificationCodeRequest;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 验证统一凭据插件契约：密码/验证码凭据的转换、类型校验与必填字段校验
 * 全部由插件默认实现完成，宿主不参与凭据语义。
 *
 * @author kewen
 * @since 2026-12-07
 */
class CredentialAuthenticationPluginTest {

    private static final AuthenticationPluginInstanceView INSTANCE_VIEW =
            new AuthenticationPluginInstanceView("sms-code", "system_plugin_sms_code", "SMS Login", "{}");

    private static final AuthTraceView TRACE_VIEW =
            new AuthTraceView("trace-1", "login-1", "sms-code",
                    null, 1L, 4102444800L);

    @Test
    void inlinePluginMapsPasswordCredential() {
        FakeInlinePlugin plugin = new FakeInlinePlugin();

        AuthResult result = plugin.authenticate(
                request(AuthCredential.password("admin", "admin123")), TRACE_VIEW);

        assertNotNull(result);
        assertEquals("admin", result.principal().username());
        assertEquals("trace-1", plugin.received.traceId());
        assertEquals("admin", plugin.received.username());
        assertEquals("admin123", plugin.received.password());
        assertSame(INSTANCE_VIEW, plugin.received.authenticationPluginInstanceView());
        assertSame(TRACE_VIEW, plugin.trace);
    }

    @Test
    void inlinePluginRejectsWrongCredentialType() {
        FakeInlinePlugin plugin = new FakeInlinePlugin();

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(
                        request(AuthCredential.verificationCode("13900000003", "123456")), TRACE_VIEW));

        assertEquals("INVALID_CREDENTIAL", error.getCode());
        assertEquals(ErrorCategory.USAGE, error.getCategory());
        assertNull(plugin.received);
    }

    @Test
    void inlinePluginRejectsMissingFields() {
        FakeInlinePlugin plugin = new FakeInlinePlugin();
        AuthCredential credential = new AuthCredential(
                AuthCredential.TYPE_PASSWORD, Map.of("username", "admin"));

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(request(credential), TRACE_VIEW));

        assertEquals("INVALID_CREDENTIAL", error.getCode());
        assertEquals(ErrorCategory.USAGE, error.getCategory());
        assertNull(plugin.received);
    }

    @Test
    void verificationCodePluginMapsCredential() {
        FakeCodePlugin plugin = new FakeCodePlugin();

        AuthResult result = plugin.authenticate(
                request(AuthCredential.verificationCode("13900000003", "123456")), TRACE_VIEW);

        assertNotNull(result);
        assertEquals("admin", result.principal().username());
        assertEquals("13900000003", plugin.received.destination());
        assertEquals("123456", plugin.received.code());
        assertSame(INSTANCE_VIEW, plugin.received.authenticationPluginInstanceView());
        assertSame(TRACE_VIEW, plugin.trace);
    }

    @Test
    void verificationCodePluginRejectsWrongCredentialType() {
        FakeCodePlugin plugin = new FakeCodePlugin();

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(
                        request(AuthCredential.password("admin", "admin123")), TRACE_VIEW));

        assertEquals("INVALID_CREDENTIAL", error.getCode());
        assertEquals(ErrorCategory.USAGE, error.getCategory());
        assertNull(plugin.received);
    }

    @Test
    void verificationCodePluginRejectsMissingFields() {
        FakeCodePlugin plugin = new FakeCodePlugin();
        AuthCredential credential = new AuthCredential(
                AuthCredential.TYPE_VERIFICATION_CODE, Map.of("destination", "13900000003"));

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(request(credential), TRACE_VIEW));

        assertEquals("INVALID_CREDENTIAL", error.getCode());
        assertEquals(ErrorCategory.USAGE, error.getCategory());
        assertNull(plugin.received);
    }

    @Test
    void firstStepTraceViewHasNoExpectedUserId() {
        assertNull(TRACE_VIEW.expectedUserId());
    }

    @Test
    void verificationCodePluginSecondStepAllowsMissingDestination() {
        FakeCodePlugin plugin = new FakeCodePlugin();
        AuthTraceView step2Trace = new AuthTraceView("trace-2", "login-1", "sms-code",
                null, 1L, 4102444800L, 42L);
        AuthCredential credential = new AuthCredential(
                AuthCredential.TYPE_VERIFICATION_CODE, Map.of("code", "123456"));

        AuthResult result = plugin.authenticate(request(credential), step2Trace);

        assertNotNull(result);
        assertNull(plugin.received.destination());
        assertEquals("123456", plugin.received.code());
        assertEquals(42L, plugin.trace.expectedUserId());
    }

    @Test
    void verificationCodePluginFirstStepRejectsMissingDestination() {
        FakeCodePlugin plugin = new FakeCodePlugin();
        AuthCredential credential = new AuthCredential(
                AuthCredential.TYPE_VERIFICATION_CODE, Map.of("code", "123456"));

        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> plugin.authenticate(request(credential), TRACE_VIEW));

        assertEquals("INVALID_CREDENTIAL", error.getCode());
        assertEquals(ErrorCategory.USAGE, error.getCategory());
        assertNull(plugin.received);
    }

    private AuthCredentialRequest request(AuthCredential credential) {
        return new AuthCredentialRequest("trace-1", INSTANCE_VIEW, credential);
    }

    private static final class FakeInlinePlugin implements InlineAuthenticationPlugin {

        private AuthRequest received;
        private AuthTraceView trace;

        @Override
        public String authenticationPluginId() {
            return "fake_inline";
        }

        @Override
        public String displayName() {
            return "Fake Inline";
        }

        @Override
        public String buildAuthUrl(AuthenticationPluginInstanceView instanceView,
                                  String traceId, String redirectUri) {
            return "/fake";
        }

        @Override
        public AuthResult authenticate(AuthRequest request, AuthTraceView trace) {
            this.received = request;
            this.trace = trace;
            return AuthResult.success("admin", 1L, "E0001", "Administrator");
        }
    }

    private static final class FakeCodePlugin implements VerificationCodeAuthenticationPlugin {

        private VerifyVerificationCodeRequest received;
        private AuthTraceView trace;

        @Override
        public String authenticationPluginId() {
            return "fake_code";
        }

        @Override
        public String displayName() {
            return "Fake Code";
        }

        @Override
        public String buildAuthUrl(AuthenticationPluginInstanceView instanceView,
                                  String traceId, String redirectUri) {
            return "/fake";
        }

        @Override
        public int sendCode(SendVerificationCodeRequest request, AuthTraceView trace) {
            return 60;
        }

        @Override
        public AuthResult verifyCode(VerifyVerificationCodeRequest request, AuthTraceView trace) {
            this.received = request;
            this.trace = trace;
            return AuthResult.success("admin", 1L, "E0001", "Administrator");
        }
    }
}
