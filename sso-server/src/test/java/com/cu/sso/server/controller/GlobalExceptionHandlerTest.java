package com.cu.sso.server.controller;

import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.plugin.core.model.PluginErrorCode;
import com.cu.sso.server.model.ApiResult;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证插件契约异常按短信渠道错误码映射为宿主统一错误响应。
 *
 * @author kewen
 * @since 2026-12-07
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void mapsSmsPluginWireCodesToHostErrorCodes() {
        assertMapped(PluginErrorCode.INVALID_PHONE_NUMBER, "INVALID_PHONE_NUMBER");
        assertMapped(PluginErrorCode.SMS_SEND_FAILED, "SMS_SEND_FAILED");
        assertMapped(PluginErrorCode.SMS_SEND_LIMIT_EXCEEDED, "SMS_SEND_LIMIT_EXCEEDED");
    }

    @Test
    void mapsUnknownWireCodeToGenericAuthenticationFailure() {
        assertMapped(PluginErrorCode.SMS_SEND_FAILED, "UNKNOWN_SMS_CODE",
                "AUTHENTICATION_FAILED");
    }

    private void assertMapped(PluginErrorCode pluginCode, String wireCode) {
        assertMapped(pluginCode, wireCode, wireCode);
    }

    private void assertMapped(PluginErrorCode pluginCode, String wireCode, String expectedCode) {
        ApiResult<Void> result = handler.handleAuthenticationPluginException(
                new AuthenticationPluginException(pluginCode, wireCode));

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getCode()).isEqualTo(expectedCode);
    }
}
