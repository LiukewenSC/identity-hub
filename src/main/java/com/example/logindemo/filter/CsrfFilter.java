package com.example.logindemo.filter;

import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.service.impl.SessionCookieManager;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * CSRF 校验过滤器：非安全方法且未豁免的请求，必须携带与 cookie 一致的
 * __csrf_token 查询参数，否则返回 403 JSON。过滤器顺序为 20
 * （在 SecuritySSOFilter 之后执行）。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Component
@Order(20)
public class CsrfFilter extends OncePerRequestFilter {

    /** 会话 cookie 管理器，用于读取 CSRF cookie。 */
    private final SessionCookieManager sessionCookieManager;

    public CsrfFilter(SessionCookieManager sessionCookieManager) {
        this.sessionCookieManager = sessionCookieManager;
    }

    /** 豁免 GET/HEAD/OPTIONS、token 端点、插件认证端点与 init_login_state（此时尚无 CSRF cookie）。 */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String method = request.getMethod();
        if ("GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method) || "OPTIONS".equalsIgnoreCase(method)) {
            return true;
        }
        String path = request.getRequestURI();
        // Skip token endpoint (external client calls)
        if ("/oauth/token".equals(path)) {
            return true;
        }
        // Skip plugin authenticate endpoints
        if (path.startsWith("/api/bff/v2.0/public/authenticate/")) {
            return true;
        }
        // Skip init_login_state (no CSRF cookie set yet at login start)
        if (path.endsWith("/init_login_state")) {
            return true;
        }
        return false;
    }

    /** 比对查询参数与 cookie 中的 CSRF 令牌，不一致时直接输出 403 JSON。 */
    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        // __csrf_token comes as a QUERY parameter even on POST requests (EO behavior)
        String paramToken = request.getParameter("__csrf_token");
        String cookieToken = sessionCookieManager.readCsrfToken(request);

        if (cookieToken == null || paramToken == null || !cookieToken.equals(paramToken)) {
            response.setStatus(403);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"success\":false,\"code\":\"" + ErrorCode.INVALID_CSRF_TOKEN.getCode()
                    + "\",\"message\":\"" + ErrorCode.INVALID_CSRF_TOKEN.getMessage() + "\"}");
            return;
        }

        filterChain.doFilter(request, response);
    }
}
