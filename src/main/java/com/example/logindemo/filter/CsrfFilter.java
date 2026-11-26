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

@Component
@Order(20)
public class CsrfFilter extends OncePerRequestFilter {

    private final SessionCookieManager sessionCookieManager;

    public CsrfFilter(SessionCookieManager sessionCookieManager) {
        this.sessionCookieManager = sessionCookieManager;
    }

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
