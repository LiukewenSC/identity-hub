package com.cu.identityhub.kernel.web.security;

import com.cu.identityhub.core.exception.AuthorizationException;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.kernel.application.service.ApplicationLogoutService;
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
        String path = effectivePath(request);
        // 跳过 token 端点（外部客户端调用）：兼容路径与插件路径
        if ("/oauth/token".equals(path)
                || (path.startsWith("/application/") && path.endsWith("/token"))) {
            return true;
        }
        // 登出豁免只覆盖到达入口：外部 RP/SP 以浏览器跳转或表单 POST 抵达时不带本系统
        // CSRF 参数，其安全性由插件参数校验与服务端一次性确认令牌保障；确认页的同源
        // 提交回带确认令牌参数，必须改走双提交校验，不能继续享受到达豁免。
        if (path.startsWith("/application/") && path.endsWith("/logout")) {
            return request.getParameter(ApplicationLogoutService.CONFIRMATION_TOKEN_PARAMETER) == null;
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

    /**
     * 派生匹配用路径：优先 servletPath+pathInfo（容器已剥离上下文与分号参数），
     * 不可用时回退请求 URI 并按段剥离分号参数，保证带 ;params 的请求与容器分发口径一致，
     * 不会因原始 URI 形态不同而绕过或误伤豁免判定。
     */
    private String effectivePath(HttpServletRequest request) {
        String servletPath = request.getServletPath() == null ? "" : request.getServletPath();
        String pathInfo = request.getPathInfo() == null ? "" : request.getPathInfo();
        String combined = servletPath + pathInfo;
        String raw;
        if (combined.startsWith("/")) {
            raw = combined;
        } else {
            raw = request.getRequestURI() == null ? "" : request.getRequestURI();
            String contextPath = request.getContextPath();
            if (contextPath != null && !contextPath.isBlank() && raw.startsWith(contextPath)) {
                raw = raw.substring(contextPath.length());
            }
        }
        StringBuilder normalized = new StringBuilder(raw.length());
        String[] segments = raw.split("/", -1);
        for (int i = 0; i < segments.length; i++) {
            if (i > 0) {
                normalized.append('/');
            }
            int semicolon = segments[i].indexOf(';');
            normalized.append(semicolon >= 0 ? segments[i].substring(0, semicolon) : segments[i]);
        }
        return normalized.length() == 0 ? "/" : normalized.toString();
    }

    /** 比对查询参数与 cookie 中的 CSRF 令牌，不一致时抛出权限异常。 */
    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        // __csrf_token 即使 POST 也以查询参数传递（沿用 EO 行为）；确认页表单把同一
        // 参数写进 action 查询串，Servlet 的 getParameter 同样能读到表单字段，故无差异。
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
