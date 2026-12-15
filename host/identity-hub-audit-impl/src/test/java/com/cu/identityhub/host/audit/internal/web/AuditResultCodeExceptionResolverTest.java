package com.cu.identityhub.host.audit.internal.web;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.host.audit.AuditRequestAttributes;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.http.HttpMethod;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证审计结果码异常解析器的码提取与放行语义。
 *
 * @author kewen
 * @since 2026-12-15
 */
class AuditResultCodeExceptionResolverTest {

    private final AuditResultCodeExceptionResolver resolver = new AuditResultCodeExceptionResolver();

    @Test
    void marksBusinessExceptionCodeAndReturnsNull() {
        MockHttpServletRequest request = new MockHttpServletRequest();

        Object view = resolver.resolveException(request, new MockHttpServletResponse(), null,
                new BusinessException(CommonErrors.BAD_REQUEST));

        assertThat(view).isNull();
        assertThat(request.getAttribute(AuditRequestAttributes.RESULT_CODE)).isEqualTo("BAD_REQUEST");
    }

    @Test
    void mapsKnownExceptionTypesToStableCodes() {
        assertThat(codeOf(new IllegalArgumentException("bad"))).isEqualTo("BAD_REQUEST");
        assertThat(codeOf(new DataAccessResourceFailureException("db"))).isEqualTo("INTERNAL_ERROR");
        assertThat(codeOf(new NoHandlerFoundException("GET", "/missing", null)))
                .isEqualTo("NOT_FOUND");
        assertThat(codeOf(new NoResourceFoundException(HttpMethod.GET, "/missing", "/missing")))
                .isEqualTo("NOT_FOUND");
    }

    @Test
    void leavesUnknownExceptionUnmarked() {
        MockHttpServletRequest request = new MockHttpServletRequest();

        Object view = resolver.resolveException(request, new MockHttpServletResponse(), null,
                new IllegalStateException("unknown"));

        assertThat(view).isNull();
        assertThat(request.getAttribute(AuditRequestAttributes.RESULT_CODE)).isNull();
    }

    private Object codeOf(Exception exception) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        resolver.resolveException(request, new MockHttpServletResponse(), null, exception);
        return request.getAttribute(AuditRequestAttributes.RESULT_CODE);
    }
}
