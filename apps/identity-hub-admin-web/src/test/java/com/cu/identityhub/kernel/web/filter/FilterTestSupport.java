package com.cu.identityhub.kernel.web.filter;

import com.cu.identityhub.core.exception.IdentityHubException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import com.cu.identityhub.core.exception.AuthorizationException;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.web.ApiResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;
import tools.jackson.databind.ObjectMapper;

/**
 * 过滤器测试支持：构造一个把异常交给 GlobalExceptionHandler 的异常解析器。
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class FilterTestSupport {

    private FilterTestSupport() {
    }

    /** 构造复用统一异常处理器的过滤器异常桥。 */
    public static FilterExceptionBridge bridge() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        HandlerExceptionResolver resolver = (request, response, handlerMethod, ex) ->
                resolve(handler, request, response, ex);
        return new FilterExceptionBridge(resolver, new ObjectMapper());
    }

    private static ModelAndView resolve(GlobalExceptionHandler handler, HttpServletRequest request,
                                        HttpServletResponse response, Exception ex) {
        ResponseEntity<ApiResult<Void>> entity = switch (ex) {
            case AuthenticationException authentication ->
                    handler.handleAuthentication(authentication, request);
            case AuthorizationException authorization ->
                    handler.handleAuthorization(authorization, request);
            case BusinessException business -> handler.handleBusiness(business, request);
            case IdentityHubException identityHub -> handler.handleIdentityHub(identityHub, request);
            default -> null;
        };
        if (entity == null) {
            return null;
        }
        try {
            response.setStatus(entity.getStatusCode().value());
            response.setContentType("application/json;charset=UTF-8");
            new ObjectMapper().writeValue(response.getWriter(), entity.getBody());
        } catch (Exception e) {
            throw new IllegalStateException("failed to write filter error", e);
        }
        return new ModelAndView();
    }
}
