package com.cu.sso.plugin.core;

import com.cu.sso.plugin.core.model.PluginErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 验证码相关插件错误码必须与宿主对外错误码字符串保持一致，
 * 否则宿主按字符串映射时会退化为通用认证失败。
 *
 * @author kewen
 * @since 2026-12-07
 */
class PluginErrorCodeTest {

    @Test
    void verificationCodeCodesUseHostCompatibleWireValues() {
        assertEquals("VERIFICATION_CODE_INVALID",
                PluginErrorCode.VERIFICATION_CODE_INVALID.getDefaultCode());
        assertEquals("VERIFICATION_CODE_EXPIRED",
                PluginErrorCode.VERIFICATION_CODE_EXPIRED.getDefaultCode());
        assertEquals("VERIFICATION_CODE_ATTEMPTS_EXCEEDED",
                PluginErrorCode.VERIFICATION_CODE_ATTEMPTS_EXCEEDED.getDefaultCode());
        assertEquals("VERIFICATION_CODE_RESEND_TOO_SOON",
                PluginErrorCode.VERIFICATION_CODE_RESEND_TOO_SOON.getDefaultCode());
        assertEquals("EMAIL_SEND_FAILED",
                PluginErrorCode.EMAIL_SEND_FAILED.getDefaultCode());
        assertEquals("INVALID_EMAIL_ADDRESS",
                PluginErrorCode.INVALID_EMAIL_ADDRESS.getDefaultCode());
        assertEquals("INVALID_CREDENTIAL",
                PluginErrorCode.INVALID_CREDENTIAL.getDefaultCode());
        assertEquals("INVALID_PHONE_NUMBER",
                PluginErrorCode.INVALID_PHONE_NUMBER.getDefaultCode());
        assertEquals("SMS_SEND_FAILED",
                PluginErrorCode.SMS_SEND_FAILED.getDefaultCode());
        assertEquals("SMS_SEND_LIMIT_EXCEEDED",
                PluginErrorCode.SMS_SEND_LIMIT_EXCEEDED.getDefaultCode());
    }
}
