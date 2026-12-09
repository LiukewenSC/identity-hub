package com.cu.sso.server.filter;

import com.cu.sso.core.exception.ErrorCategory;
import com.cu.sso.plugin.core.exception.AuthenticationException;
import com.cu.sso.server.config.AppProperties;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.CommonErrors;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 管理接口静态令牌过滤器：只拦截 /api/admin/**，校验 X-Admin-Token。
 * 未配置令牌时整体禁用管理接口；令牌不匹配时返回 401，不提示任何令牌内容。
 * 失败由 FilterExceptionBridge 交给 GlobalExceptionHandler 统一输出。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Component
@Order(15)
public class AdminTokenFilter extends OncePerRequestFilter {

    private static final String HEADER = "X-Admin-Token";

    private final AppProperties appProperties;

    public AdminTokenFilter(AppProperties appProperties) {
        this.appProperties = appProperties;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !(path.equals("/api/admin") || path.startsWith("/api/admin/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String expected = appProperties.getAdminToken();

        // 未配置令牌时整体关闭管理面，避免“默认无鉴权”被误用；公开登录不受影响。
        if (expected == null || expected.isBlank()) {
            throw new BusinessException(CommonErrors.ADMIN_API_DISABLED, ErrorCategory.UNAVAILABLE, null);
        }

        String actual = request.getHeader(HEADER);
        // 缺失和错误统一返回 401，不区分具体原因，也不回显令牌内容。
        if (actual == null || !constantTimeEquals(expected, actual)) {
            throw new AuthenticationException(CommonErrors.INVALID_ADMIN_TOKEN);
        }

        filterChain.doFilter(request, response);
    }

    /** 使用 MessageDigest.isEqual 做常量时间比较，降低令牌被计时侧信道猜测的风险。 */
    private boolean constantTimeEquals(String expected, String actual) {
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8));
    }
}
