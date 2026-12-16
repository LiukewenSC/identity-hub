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
import java.util.Locale;
import java.util.Optional;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 用户端登录会话过滤器：只拦截 `/api/portal/v1/**`，校验门户会话 Cookie。
 * 无有效会话统一返回 401 `PORTAL_SESSION_REQUIRED`；换码端点豁免（此时尚无会话）。
 * 路径判定以 servletPath+pathInfo 为准并按段剥离分号参数，与容器分发口径一致，
 * 拒绝 %3b/%2f/.. 等异常编码形态，防止用原始 URI 形态绕过会话校验。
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

    /** 受保护路径根。 */
    private static final String PROTECTED_ROOT = "/api/portal";

    /** 门户应用启动端点路径前缀（整页导航，无会话时重定向门户前端而非返回 401 JSON）。 */
    private static final String LAUNCH_PATH_PREFIX = "/api/portal/v1/applications/";

    /** 门户应用启动端点路径后缀。 */
    private static final String LAUNCH_PATH_SUFFIX = "/launch";

    /** 门户前端首页路径（无会话发起启动时重定向到此，由前端既有登录流程接管）。 */
    private static final String PORTAL_HOME_PATH = "/frontend/portal/";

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
        // 异常编码且指向受保护区域的请求一律进入过滤（在 doFilterInternal 中拒绝），
        // 不能因为原始 URI 形态不匹配前缀就放行到控制器分发。
        if (isAnomalousPath(request) && looksProtected(request)) {
            return false;
        }
        String path = effectivePath(request);
        if (EXCHANGE_PATH.equals(path) && !isAnomalousPath(request)) {
            return true;
        }
        return !isProtected(path);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        // %3b/%2f/.. 等异常形态即便携带有效会话也拒绝：匹配口径与容器分发不一致的
        // 请求不进入业务端点，避免编码差异成为绕过会话校验的旁路。
        if (isAnomalousPath(request)) {
            throw new AuthenticationException(InternalAppEnd.PORTAL.getSessionRequiredError());
        }
        String sessionId = InternalAppSessionCookies.read(request, InternalAppEnd.PORTAL);
        Optional<InternalAppSession> session = loginClient.validateSession(InternalAppEnd.PORTAL, sessionId);
        if (session.isEmpty()) {
            // 启动端点由磁贴整页导航进入：无会话时停在裸 401 JSON 上没有意义，
            // 重定向到门户前端由其既有登录流程接管；其余接口仍统一返回 401。
            if (isLaunchPath(effectivePath(request))) {
                response.sendRedirect(PORTAL_HOME_PATH);
                return;
            }
            throw new AuthenticationException(InternalAppEnd.PORTAL.getSessionRequiredError());
        }
        request.setAttribute(SESSION_ATTRIBUTE, session.get());
        filterChain.doFilter(request, response);
    }

    /** 判断规范化路径是否位于受保护根之下（含根本身）。 */
    private boolean isProtected(String path) {
        return PROTECTED_ROOT.equals(path) || path.startsWith(PROTECTED_ROOT + "/");
    }

    /**
     * 判断原始路径是否指向受保护区域：先按规范化口径匹配，异常编码时仅为判定目的做
     * %2f→/、%3b→; 的解码再匹配（解码结果只用于是否拦截，不用于放行）。
     */
    private boolean looksProtected(HttpServletRequest request) {
        if (isProtected(effectivePath(request))) {
            return true;
        }
        String decoded = rawPath(request)
                .replaceAll("(?i)%2f", "/")
                .replaceAll("(?i)%3b", ";");
        return isProtected(stripPathParameters(decoded));
    }

    /**
     * 检测异常编码形态：%3b（编码分号）、%2f（编码斜杠）、%5c（编码反斜杠）
     * 或任一段为 . / ..（点段）。正常客户端不需要这些形态，出现即按攻击面处理。
     */
    private boolean isAnomalousPath(HttpServletRequest request) {
        String raw = rawPath(request);
        if (raw == null || raw.isEmpty()) {
            return false;
        }
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.contains("%3b") || lower.contains("%2f") || lower.contains("%5c")) {
            return true;
        }
        for (String segment : raw.split("/", -1)) {
            String stripped = stripSegmentParameters(segment);
            if (".".equals(stripped) || "..".equals(stripped)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 派生匹配用路径：优先 servletPath+pathInfo（容器已剥离上下文与分号参数），
     * 不可用时回退请求 URI 并按段剥离分号参数，与 DispatcherServlet 的映射口径对齐。
     */
    private String effectivePath(HttpServletRequest request) {
        return stripPathParameters(rawPath(request));
    }

    /** 原始候选路径（未剥离分号参数）：servletPath+pathInfo 可用时用之，否则请求 URI 去上下文。 */
    private String rawPath(HttpServletRequest request) {
        String servletPath = request.getServletPath() == null ? "" : request.getServletPath();
        String pathInfo = request.getPathInfo() == null ? "" : request.getPathInfo();
        String combined = servletPath + pathInfo;
        if (combined.startsWith("/")) {
            return combined;
        }
        String raw = request.getRequestURI() == null ? "" : request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isBlank() && raw.startsWith(contextPath)) {
            raw = raw.substring(contextPath.length());
        }
        return raw;
    }

    /** 按段剥离分号参数（;jsessionid 等），保留路径结构不变。 */
    private String stripPathParameters(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "/";
        }
        StringBuilder normalized = new StringBuilder(raw.length());
        String[] segments = raw.split("/", -1);
        for (int i = 0; i < segments.length; i++) {
            if (i > 0) {
                normalized.append('/');
            }
            normalized.append(stripSegmentParameters(segments[i]));
        }
        return normalized.length() == 0 ? "/" : normalized.toString();
    }

    /** 剥离单段路径中的分号参数后缀。 */
    private String stripSegmentParameters(String segment) {
        int semicolon = segment.indexOf(';');
        return semicolon >= 0 ? segment.substring(0, semicolon) : segment;
    }

    /**
     * 判断规范化路径是否为应用启动端点：/api/portal/v1/applications/{id}/launch，id 不得为空或含斜杠。
     *
     * @param path 规范化请求路径
     * @return 是否为启动端点路径
     */
    private boolean isLaunchPath(String path) {
        if (path == null || !path.startsWith(LAUNCH_PATH_PREFIX) || !path.endsWith(LAUNCH_PATH_SUFFIX)) {
            return false;
        }
        String instanceId = path.substring(
                LAUNCH_PATH_PREFIX.length(), path.length() - LAUNCH_PATH_SUFFIX.length());
        return !instanceId.isBlank() && !instanceId.contains("/");
    }
}
