package com.cu.identityhub.admin.security;

import com.cu.identityhub.host.audit.AuditActor;
import com.cu.identityhub.host.audit.AuditActorType;
import com.cu.identityhub.host.audit.AuditRequestAttributes;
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
 * 管理端登录会话过滤器：只拦截 `/api/admin/**`，校验管理端会话 Cookie。
 * 无有效会话统一返回 401 `ADMIN_SESSION_REQUIRED`；换码端点豁免（此时尚无会话）。
 * 失败由 FilterExceptionBridge 交给 GlobalExceptionHandler 统一输出。
 *
 * @author kewen
 * @since 2026-12-11
 */
@Component
@Order(15)
public class AdminSessionFilter extends OncePerRequestFilter {

    /** 会话在请求属性中的键，供 /me 端点读取登录人。 */
    public static final String SESSION_ATTRIBUTE = "adminInternalSession";

    /** 换码端点路径（豁免会话校验）。 */
    private static final String EXCHANGE_PATH = "/api/admin/v1/auth/exchange";

    /** 内部应用登录客户端（会话校验）。 */
    private final InternalAppLoginClient loginClient;

    /**
     * 构造会话过滤器。
     *
     * @param loginClient 内部应用登录客户端
     */
    public AdminSessionFilter(InternalAppLoginClient loginClient) {
        this.loginClient = loginClient;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (EXCHANGE_PATH.equals(path)) {
            return true;
        }
        return !(path.equals("/api/admin") || path.startsWith("/api/admin/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String sessionId = InternalAppSessionCookies.read(request, InternalAppEnd.ADMIN);
        InternalAppSession session = loginClient.validateSession(InternalAppEnd.ADMIN, sessionId)
                .orElseThrow(() -> new AuthenticationException(
                        InternalAppEnd.ADMIN.getSessionRequiredError()));
        request.setAttribute(SESSION_ATTRIBUTE, session);
        // 以中立快照暴露操作者，审计 Web 拦截器无需依赖管理端或内核类型。
        String actorId = session.getUserId() == null ? session.getSub() : String.valueOf(session.getUserId());
        String actorName = session.getName() == null ? session.getSub() : session.getName();
        request.setAttribute(AuditRequestAttributes.ACTOR,
                new AuditActor(AuditActorType.ADMIN, actorId, actorName));
        filterChain.doFilter(request, response);
    }
}
