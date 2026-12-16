package com.cu.identityhub.kernel.web.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 请求体缓存过滤器：对 JSON 写请求（POST/PUT/PATCH）包装为 CachedBodyRequestWrapper，
 * 使后续参数解析器与 MVC 拦截器可以重复读取请求体。最高优先级执行。
 * PUT/PATCH 一并包装是因为管理端功能拦截器需要预读 user.update 的 JSON 体做
 * 持有者登录标识变更判定，只包 POST 会让拦截器读空后续的参数绑定。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CachedBodyFilter extends OncePerRequestFilter {

    /** 仅包装 JSON 写请求（POST/PUT/PATCH），其余请求直接放行。 */
    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (isJsonWriteRequest(request)) {
            // 包装器构造时会读尽原始流，因此参数解析器与控制器都能反复读取同一份 JSON。
            CachedBodyRequestWrapper wrapper = new CachedBodyRequestWrapper(request);
            filterChain.doFilter(wrapper, response);
        } else {
            // GET 或非 JSON 请求没有重复解析 body 的需求，保持原请求不变。
            filterChain.doFilter(request, response);
        }
    }

    /**
     * 判断是否为携带 JSON 体的写请求（POST/PUT/PATCH）。
     *
     * @param request 当前请求
     * @return 是返回 true
     */
    private boolean isJsonWriteRequest(HttpServletRequest request) {
        String method = request.getMethod();
        boolean writeMethod = "POST".equalsIgnoreCase(method)
                || "PUT".equalsIgnoreCase(method)
                || "PATCH".equalsIgnoreCase(method);
        return writeMethod
                && request.getContentType() != null
                && request.getContentType().contains("application/json");
    }
}
