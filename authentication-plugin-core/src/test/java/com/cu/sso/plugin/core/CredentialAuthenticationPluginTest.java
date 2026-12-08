package com.cu.sso.plugin.core;

import com.cu.sso.plugin.core.model.AuthCredential;
import com.cu.sso.plugin.core.model.AuthCredentialRequest;
import com.cu.sso.plugin.core.model.AuthRequest;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.AuthTraceView;
import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.plugin.core.model.AuthenticationPluginInstanceView;
import com.cu.sso.plugin.core.model.VerificationCodeRequest;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
            new AuthTraceView("trace-1", "login-1", "sms-code", "auth_uuid_sms_code",
                    null, 1L, 4102444800L);

    @Test
    void inlinePluginMapsPasswordCredential() {
        FakeInlinePlugin plugin = new FakeInlinePlugin();

        AuthResult result = plugin.authenticate(
                request(AuthCredential.password("admin", "admin123")), TRACE_VIEW);

        assertTrue(result.isSuccess());
        assertEquals("trace-1", plugin.received.getTraceId());
        assertEquals("admin", plugin.received.getUsername());
        assertEquals("admin123", plugin.received.getPassword());
        assertSame(INSTANCE_VIEW, plugin.received.getAuthenticationPluginInstanceView());
        assertSame(TRACE_VIEW, plugin.trace);
    }

    @Test
    void inlinePluginRejectsWrongCredentialType() {
        FakeInlinePlugin plugin = new FakeInlinePlugin();

        AuthenticationPluginException error = assertThrows(AuthenticationPluginException.class,
                () -> plugin.authenticate(
                        request(AuthCredential.verificationCode("13900000003", "123456")), TRACE_VIEW));

        assertEquals("INVALID_CREDENTIAL", error.getWireCode());
        assertNull(plugin.received);
    }

    @Test
    void inlinePluginRejectsMissingFields() {
        FakeInlinePlugin plugin = new FakeInlinePlugin();
        AuthCredential credential = new AuthCredential(
                AuthCredential.TYPE_PASSWORD, Map.of("username", "admin"));

        AuthenticationPluginException error = assertThrows(AuthenticationPluginException.class,
                () -> plugin.authenticate(request(credential), TRACE_VIEW));

        assertEquals("INVALID_CREDENTIAL", error.getWireCode());
        assertNull(plugin.received);
    }

    @Test
    void verificationCodePluginMapsCredential() {
        FakeCodePlugin plugin = new FakeCodePlugin();

        AuthResult result = plugin.authenticate(
                request(AuthCredential.verificationCode("13900000003", "123456")), TRACE_VIEW);

        assertTrue(result.isSuccess());
        assertEquals("13900000003", plugin.received.getDestination());
        assertEquals("123456", plugin.received.getCode());
        assertSame(INSTANCE_VIEW, plugin.received.getAuthenticationPluginInstanceView());
        assertSame(TRACE_VIEW, plugin.trace);
    }

    @Test
    void verificationCodePluginRejectsWrongCredentialType() {
        FakeCodePlugin plugin = new FakeCodePlugin();

        AuthenticationPluginException error = assertThrows(AuthenticationPluginException.class,
                () -> plugin.authenticate(
                        request(AuthCredential.password("admin", "admin123")), TRACE_VIEW));

        assertEquals("INVALID_CREDENTIAL", error.getWireCode());
        assertNull(plugin.received);
    }

    @Test
    void verificationCodePluginRejectsMissingFields() {
        FakeCodePlugin plugin = new FakeCodePlugin();
        AuthCredential credential = new AuthCredential(
                AuthCredential.TYPE_VERIFICATION_CODE, Map.of("destination", "13900000003"));

        AuthenticationPluginException error = assertThrows(AuthenticationPluginException.class,
                () -> plugin.authenticate(request(credential), TRACE_VIEW));

        assertEquals("INVALID_CREDENTIAL", error.getWireCode());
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
            return AuthResult.success("admin", "usr_admin_001", "Administrator");
        }
    }

    private static final class FakeCodePlugin implements VerificationCodeAuthenticationPlugin {

        private VerificationCodeRequest received;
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
        public int sendCode(VerificationCodeRequest request, AuthTraceView trace) {
            return 60;
        }

        @Override
        public AuthResult verifyCode(VerificationCodeRequest request, AuthTraceView trace) {
            this.received = request;
            this.trace = trace;
            return AuthResult.success("admin", "usr_admin_001", "Administrator");
        }
    }
}
