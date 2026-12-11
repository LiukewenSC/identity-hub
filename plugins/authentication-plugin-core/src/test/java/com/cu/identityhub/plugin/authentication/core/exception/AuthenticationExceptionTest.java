package com.cu.identityhub.plugin.authentication.core.exception;

import com.cu.identityhub.core.exception.ErrorCategory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 验证认证异常工厂的错误分类、错误码与默认文案。
 *
 * @author kewen
 * @since 2026-12-09
 */
class AuthenticationExceptionTest {

    @Test
    void failedUsesAuthenticationCategory() {
        AuthenticationException exception =
                AuthenticationException.failed(AuthenticationPluginErrors.USER_IS_LOCKED);

        assertEquals("USER_IS_LOCKED", exception.getCode());
        assertEquals(ErrorCategory.AUTHENTICATION, exception.getCategory());
        assertEquals("Account is locked", exception.getPublicMessage());
    }

    @Test
    void invalidRequestUsesUsageCategory() {
        AuthenticationException exception =
                AuthenticationException.invalidRequest(AuthenticationPluginErrors.INVALID_CREDENTIAL);

        assertEquals("INVALID_CREDENTIAL", exception.getCode());
        assertEquals(ErrorCategory.USAGE, exception.getCategory());
        assertEquals("Invalid authentication credential", exception.getPublicMessage());
    }

    @Test
    void configUsesSystemCategory() {
        AuthenticationException exception = AuthenticationException.config(
                AuthenticationPluginErrors.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG);

        assertEquals("INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG", exception.getCode());
        assertEquals(ErrorCategory.SYSTEM, exception.getCategory());
        assertEquals("Authentication source configuration is invalid", exception.getPublicMessage());
    }

    @Test
    void channelFailureUsesSystemCategory() {
        AuthenticationException exception =
                AuthenticationException.channelFailure(AuthenticationPluginErrors.SMS_SEND_FAILED);

        assertEquals("SMS_SEND_FAILED", exception.getCode());
        assertEquals(ErrorCategory.SYSTEM, exception.getCategory());
    }
}
