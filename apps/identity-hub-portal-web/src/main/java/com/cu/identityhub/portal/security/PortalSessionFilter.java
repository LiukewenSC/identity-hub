package com.cu.identityhub.portal.security;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.kernel.internalclient.InternalAppEnd;
import com.cu.identityhub.kernel.internalclient.InternalAppLoginClient;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.kernel.internalclient.InternalAppSessionCookies;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 用户端登录会话过滤器：只拦截 `/api/portal/v1/**`，校验门户会话 Cookie。
 * 无有效会话统一返回 401 `PORTAL_SESSION_REQUIRED`；换码端点豁免（此时尚无会话）。
 * 失败由 FilterExceptionBridge 交给 GlobalExceptionHandler 统一输出。
 *
 * @author kewen
 * @since 2026-12-11
 */
@Component
@Order(15)
public class PortalSessionFilter extends OncePerRequestFilter {

    /** 会话在请求属性中的键，供 /me 端点读取登录人。 */
    public static final String SESSION_ATTRIBUTE = "portalInternalSession";

    /** 换码端点路径（豁免会话校验）。 */
    private static final String EXCHANGE_PATH = "/api/portal/v1/auth/exchange";

    /** 内部应用登录客户端（会话校验）。 */
    private final InternalAppLoginClient loginClient;

    /**
     * 构造会话过滤器。
     *
     * @param loginClient 内部应用登录客户端
     */
    public PortalSessionFilter(InternalAppLoginClient loginClient) {
        this.loginClient = loginClient;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (EXCHANGE_PATH.equals(path)) {
            return true;
        }
        return !(path.equals("/api/portal") || path.startsWith("/api/portal/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String sessionId = InternalAppSessionCookies.read(request, InternalAppEnd.PORTAL);
        InternalAppSession session = loginClient.validateSession(InternalAppEnd.PORTAL, sessionId)
                .orElseThrow(() -> new AuthenticationException(
                        InternalAppEnd.PORTAL.getSessionRequiredError()));
        request.setAttribute(SESSION_ATTRIBUTE, session);
        filterChain.doFilter(request, response);
    }
}
