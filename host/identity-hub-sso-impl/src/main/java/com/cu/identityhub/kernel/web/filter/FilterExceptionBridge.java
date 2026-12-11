package com.cu.identityhub.kernel.web.filter;

import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.core.web.ApiResult;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

/**
 * 过滤器异常桥：把过滤器链中抛出的异常交给 GlobalExceptionHandler 解析，
 * 使管理令牌、CSRF 等前置校验也返回统一的 ApiResult 结构。
 *
 * @author kewen
 * @since 2026-12-09
 */
@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Order(10)
public class FilterExceptionBridge extends OncePerRequestFilter {

    /** 未解析异常诊断日志；只记录异常类型，不记录请求内容。 */
    private static final Logger log = LoggerFactory.getLogger(FilterExceptionBridge.class);

    /** Spring MVC 异常解析器，复用 @RestControllerAdvice。 */
    private final HandlerExceptionResolver handlerExceptionResolver;

    /** JSON 序列化器，仅在异常解析器不可用时兜底。 */
    private final ObjectMapper objectMapper;

    public FilterExceptionBridge(
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver handlerExceptionResolver,
            ObjectMapper objectMapper) {
        this.handlerExceptionResolver = handlerExceptionResolver;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            filterChain.doFilter(request, response);
        } catch (Exception e) {
            ModelAndView resolved = handlerExceptionResolver.resolveException(request, response, null, e);
            if (resolved == null) {
                log.error("Unhandled filter exception: exception={}", e.getClass().getSimpleName());
                if (!response.isCommitted()) {
                    writeFallback(response);
                }
            }
        }
    }

    /** 异常解析器不可用时写出通用 500，避免容器错误页泄露内部细节。 */
    private void writeFallback(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        response.setContentType("application/json;charset=UTF-8");
        objectMapper.writeValue(response.getWriter(),
                ApiResult.error(CommonErrors.INTERNAL_ERROR.code(),
                        CommonErrors.INTERNAL_ERROR.resolveMessage(ErrorCategory.SYSTEM)));
    }
}
