package com.cu.identityhub.core.exception;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证统一异常基类的错误码、分类、对外文案与诊断细节。
 *
 * @author kewen
 * @since 2026-12-09
 */
class IdentityHubExceptionTest {

    private static final ErrorDefinition DEFINITION =
            new ErrorDefinition("USER_NOT_FOUND", "Authentication failed");

    @Test
    void exposesCodeCategoryAndPublicMessage() {
        TestException exception = new TestException(DEFINITION, ErrorCategory.AUTHENTICATION, null);

        assertEquals("USER_NOT_FOUND", exception.getCode());
        assertEquals(ErrorCategory.AUTHENTICATION, exception.getCategory());
        assertEquals("Authentication failed", exception.getPublicMessage());
        assertEquals("Authentication failed", exception.getMessage());
    }

    @Test
    void usesDetailForDiagnosticMessageButNotPublicMessage() {
        TestException exception = new TestException(
                DEFINITION, ErrorCategory.AUTHENTICATION, "user id 1 not found");

        assertEquals("user id 1 not found", exception.getMessage());
        assertEquals("user id 1 not found", exception.getDetail());
        assertEquals("Authentication failed", exception.getPublicMessage());
    }

    @Test
    void categoryCarriesStatusAndServerFaultFlag() {
        assertEquals(401, ErrorCategory.AUTHENTICATION.status());
        assertEquals(403, ErrorCategory.AUTHORIZATION.status());
        assertEquals(400, ErrorCategory.BUSINESS.status());
        assertEquals(404, ErrorCategory.NOT_FOUND.status());
        assertEquals(503, ErrorCategory.UNAVAILABLE.status());
        assertEquals(500, ErrorCategory.SYSTEM.status());
        assertFalse(ErrorCategory.BUSINESS.serverFault());
        assertTrue(ErrorCategory.SYSTEM.serverFault());
    }

    @Test
    void rejectsMissingDefinitionOrCategory() {
        assertThrows(IllegalArgumentException.class,
                () -> new TestException(null, ErrorCategory.BUSINESS, null));
        assertThrows(IllegalArgumentException.class,
                () -> new TestException(DEFINITION, null, null));
    }

    /** 测试用异常实现。 */
    private static final class TestException extends IdentityHubException {

        private TestException(ErrorDefinition definition, ErrorCategory category, String detail) {
            super(definition, category, detail);
        }
    }
}
