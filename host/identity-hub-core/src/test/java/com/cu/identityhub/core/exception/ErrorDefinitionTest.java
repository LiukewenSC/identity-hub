package com.cu.identityhub.core.exception;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证错误定义的错误码校验与文案回退行为。
 *
 * @author kewen
 * @since 2026-12-09
 */
class ErrorDefinitionTest {

    @Test
    void acceptsStableCodeAndTrimsMessage() {
        ErrorDefinition definition = new ErrorDefinition("INVALID_LOGIN_STATE", "  Login state is invalid  ");

        assertEquals("INVALID_LOGIN_STATE", definition.code());
        assertEquals("Login state is invalid", definition.message());
    }

    @Test
    void rejectsBlankCode() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new ErrorDefinition(" ", "message"));

        assertTrue(error.getMessage().contains("code"));
    }

    @Test
    void rejectsInvalidCodeFormat() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new ErrorDefinition("INVALID-LOGIN", "message"));

        assertTrue(error.getMessage().contains("format"));
    }

    @Test
    void fallsBackToCategoryMessageWhenMessageMissing() {
        assertEquals("Authentication failed", new ErrorDefinition("USER_NOT_FOUND", null)
                .resolveMessage(ErrorCategory.AUTHENTICATION));
        assertEquals("Request failed", new ErrorDefinition("USER_NOT_FOUND", "  ")
                .resolveMessage(ErrorCategory.BUSINESS));
    }

    @Test
    void usesOwnMessageWhenPresent() {
        assertEquals("Account is locked", new ErrorDefinition("USER_IS_LOCKED", "Account is locked")
                .resolveMessage(ErrorCategory.AUTHENTICATION));
    }
}
