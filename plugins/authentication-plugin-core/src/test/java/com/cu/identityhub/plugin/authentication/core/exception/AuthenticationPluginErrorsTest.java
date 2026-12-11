package com.cu.identityhub.plugin.authentication.core.exception;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 验证认证插件错误定义的对外错误码保持稳定。
 *
 * @author kewen
 * @since 2026-12-09
 */
class AuthenticationPluginErrorsTest {

    @Test
    void verificationCodeCodesRemainStable() {
        assertEquals("VERIFICATION_CODE_INVALID", AuthenticationPluginErrors.VERIFICATION_CODE_INVALID.code());
        assertEquals("VERIFICATION_CODE_EXPIRED", AuthenticationPluginErrors.VERIFICATION_CODE_EXPIRED.code());
        assertEquals("VERIFICATION_CODE_ATTEMPTS_EXCEEDED",
                AuthenticationPluginErrors.VERIFICATION_CODE_ATTEMPTS_EXCEEDED.code());
        assertEquals("VERIFICATION_CODE_RESEND_TOO_SOON",
                AuthenticationPluginErrors.VERIFICATION_CODE_RESEND_TOO_SOON.code());
    }

    @Test
    void channelCodesRemainStable() {
        assertEquals("EMAIL_SEND_FAILED", AuthenticationPluginErrors.EMAIL_SEND_FAILED.code());
        assertEquals("INVALID_EMAIL_ADDRESS", AuthenticationPluginErrors.INVALID_EMAIL_ADDRESS.code());
        assertEquals("INVALID_PHONE_NUMBER", AuthenticationPluginErrors.INVALID_PHONE_NUMBER.code());
        assertEquals("SMS_SEND_FAILED", AuthenticationPluginErrors.SMS_SEND_FAILED.code());
        assertEquals("SMS_SEND_LIMIT_EXCEEDED", AuthenticationPluginErrors.SMS_SEND_LIMIT_EXCEEDED.code());
        assertEquals("NOTIFICATION_CHANNEL_NOT_CONFIGURED",
                AuthenticationPluginErrors.NOTIFICATION_CHANNEL_NOT_CONFIGURED.code());
    }

    @Test
    void protocolCodesRemainStable() {
        assertEquals("INVALID_PROTOCOL_STATE", AuthenticationPluginErrors.INVALID_PROTOCOL_STATE.code());
        assertEquals("OIDC_DISCOVERY_FAILED", AuthenticationPluginErrors.OIDC_DISCOVERY_FAILED.code());
        assertEquals("OIDC_JWKS_FAILED", AuthenticationPluginErrors.OIDC_JWKS_FAILED.code());
        assertEquals("OIDC_TOKEN_EXCHANGE_FAILED", AuthenticationPluginErrors.OIDC_TOKEN_EXCHANGE_FAILED.code());
        assertEquals("OIDC_INVALID_STATE", AuthenticationPluginErrors.OIDC_INVALID_STATE.code());
        assertEquals("OIDC_INVALID_ID_TOKEN", AuthenticationPluginErrors.OIDC_INVALID_ID_TOKEN.code());
    }
}
