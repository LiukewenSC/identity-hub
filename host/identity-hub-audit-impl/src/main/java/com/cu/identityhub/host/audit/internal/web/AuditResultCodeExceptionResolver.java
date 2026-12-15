package com.cu.identityhub.host.audit.internal.web;

import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.core.exception.IdentityHubException;
import com.cu.identityhub.host.audit.AuditRequestAttributes;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 审计结果码异常解析器：把稳定的失败结果码写入请求属性后放行既有解析器链。
 *
 * <p>本解析器不产生响应，只做标记：统一业务异常取自身错误码，其余已知类型映射固定码，
 * 未知类型不写，由审计拦截器按响应状态兜底。全局异常处理保持唯一响应来源，
 * 不再需要逐处理器回写审计信息。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AuditResultCodeExceptionResolver implements HandlerExceptionResolver {

    /**
     * 提取结果码写入请求属性并返回 null，交由后续解析器处理异常响应。
     *
     * @param request   当前请求
     * @param response  当前响应
     * @param handler   目标处理器
     * @param exception 逃逸异常
     * @return 恒为 null，表示本解析器不处理响应
     */
    @Override
    public ModelAndView resolveException(HttpServletRequest request, HttpServletResponse response,
                                         Object handler, Exception exception) {
        String code = resultCode(exception);
        if (code != null) {
            request.setAttribute(AuditRequestAttributes.RESULT_CODE, code);
        }
        return null;
    }

    /**
     * 按异常类型提取稳定结果码；未知类型返回 null 表示不写属性。
     *
     * @param exception 逃逸异常
     * @return 稳定结果码，无映射时为空
     */
    private String resultCode(Exception exception) {
        if (exception instanceof IdentityHubException identityHubException) {
            return identityHubException.getCode();
        }
        if (exception instanceof IllegalArgumentException) {
            return CommonErrors.BAD_REQUEST.code();
        }
        if (exception instanceof DataAccessException) {
            return CommonErrors.INTERNAL_ERROR.code();
        }
        if (exception instanceof NoHandlerFoundException || exception instanceof NoResourceFoundException) {
            return CommonErrors.NOT_FOUND.code();
        }
        return null;
    }
}
