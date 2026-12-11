package com.cu.identityhub.kernel.web.security;

import com.cu.identityhub.core.exception.AuthorizationException;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.kernel.web.security.SessionCookieManager;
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
 * __csrf_token 查询参数，否则抛出权限异常。失败由 FilterExceptionBridge
 * 交给 GlobalExceptionHandler 统一输出 ApiResult。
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
        // 安全方法不改变服务端状态，因此不要求 CSRF 令牌。
        if ("GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method) || "OPTIONS".equalsIgnoreCase(method)) {
            return true;
        }
        String path = request.getRequestURI();
        // 跳过 token 端点（外部客户端调用）：兼容路径与插件路径
        if ("/oauth/token".equals(path)
                || (path.startsWith("/application/") && path.endsWith("/token"))) {
            return true;
        }
        // 跳过统一登出端点（外部 RP/SP 以浏览器跳转或表单 POST 抵达，不携带本系统 CSRF 参数）：
        // 其安全性由插件的 hint/LogoutRequest 校验与无有效凭据时的强制确认保障，不靠双提交校验。
        if (path.startsWith("/application/") && path.endsWith("/logout")) {
            return true;
        }
        // 跳过插件认证端点
        if (path.startsWith("/api/bff/v2.0/public/authenticate/")) {
            return true;
        }
        // 两端登录换码端点尚无登录会话，以授权码 + state 绑定抗 CSRF，与 token 端点同等待遇
        if ("/api/admin/v1/auth/exchange".equals(path) || "/api/portal/v1/auth/exchange".equals(path)) {
            return true;
        }
        // 跳过 init_login_state（登录开始时尚未下发 CSRF cookie）
        if (path.endsWith("/init_login_state")) {
            return true;
        }
        // 其他非安全方法进入双提交校验：请求参数与 cookie 必须携带相同随机值。
        return false;
    }

    /** 比对查询参数与 cookie 中的 CSRF 令牌，不一致时抛出权限异常。 */
    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        // __csrf_token 即使 POST 也以查询参数传递（沿用 EO 行为）
        String paramToken = request.getParameter("__csrf_token");
        String cookieToken = sessionCookieManager.readCsrfToken(request);

        if (cookieToken == null || paramToken == null || !cookieToken.equals(paramToken)) {
            // 在进入控制器前阻断请求，避免任何登录状态因伪造跨站写操作而被修改。
            throw new AuthorizationException(CommonErrors.INVALID_CSRF_TOKEN, "CSRF token mismatch");
        }

        // 校验通过才继续执行后续过滤器与控制器。
        filterChain.doFilter(request, response);
    }
}
