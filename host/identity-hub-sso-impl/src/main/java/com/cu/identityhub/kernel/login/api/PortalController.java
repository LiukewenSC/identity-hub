package com.cu.identityhub.kernel.login.api;

import com.cu.identityhub.host.audit.AuditActions;
import com.cu.identityhub.host.audit.AuditActorType;
import com.cu.identityhub.host.audit.AuditCategory;
import com.cu.identityhub.host.audit.AuditEventCommand;
import com.cu.identityhub.host.audit.AuditOutcome;
import com.cu.identityhub.host.audit.AuditRecorder;
import com.cu.identityhub.kernel.audit.AuditRequestContexts;
import com.cu.identityhub.kernel.login.api.dto.LogoutResp;
import com.cu.identityhub.kernel.login.api.dto.SetPasswordReq;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.kernel.internalclient.InternalAppEnd;
import com.cu.identityhub.kernel.internalclient.InternalAppLoginClient;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.kernel.internalclient.InternalAppSessionCookies;
import com.cu.identityhub.kernel.login.error.LoginErrors;
import com.cu.identityhub.kernel.login.service.LoginService;
import com.cu.identityhub.kernel.login.service.PortalPasswordService;
import com.cu.identityhub.kernel.web.security.SessionCookieManager;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * 门户端点：下发 CSRF cookie 与登出；同时暴露 Open API 与 BFF 两套路径前缀。
 *
 * @author kewen
 * @since 2026-09-25
 */
@RestController
@RequestMapping({"/api/open/v2.0/public/portal", "/api/bff/v2.0/public/portal"})
public class PortalController {

    /** 诊断日志；审计构造失败只记异常类，不改变改密结果。 */
    private static final Logger log = LoggerFactory.getLogger(PortalController.class);

    /** 会话 cookie 管理器。 */
    private final SessionCookieManager sessionCookieManager;

    /** 登录流程服务。 */
    private final LoginService loginService;

    /** 内部应用登录客户端，用于自助设密时校验门户端内会话。 */
    private final InternalAppLoginClient loginClient;

    /** 门户自助设密服务。 */
    private final PortalPasswordService portalPasswordService;

    /** 审计记录入口。 */
    private final AuditRecorder auditRecorder;

    public PortalController(SessionCookieManager sessionCookieManager, LoginService loginService,
                            InternalAppLoginClient loginClient, PortalPasswordService portalPasswordService,
                            AuditRecorder auditRecorder) {
        this.sessionCookieManager = sessionCookieManager;
        this.loginService = loginService;
        this.loginClient = loginClient;
        this.portalPasswordService = portalPasswordService;
        this.auditRecorder = auditRecorder;
    }

    /** 生成 CSRF 令牌并写入 cookie，供后续非安全方法请求携带。 */
    @GetMapping("/user/index")
    public ApiResult<Void> portalIndex(HttpServletResponse response) {
        // 每次访问都生成新的随机令牌并覆盖 cookie，后续写请求必须带回同一个值。
        String csrfToken = UUID.randomUUID().toString();
        sessionCookieManager.writeCsrfCookie(response, csrfToken);
        return ApiResult.ok(null);
    }

    /** 登出：删除登录会话并清理 cookie，返回跳转地址。 */
    @GetMapping("/user/logout")
    public ApiResult<LogoutResp> logout(HttpServletRequest request, HttpServletResponse response) {
        // 服务层根据 cookie 找会话并删除，然后返回 SP 首页地址。
        return ApiResult.ok(loginService.logout(request, response));
    }

    /**
     * 自助设密/改密：仅已建立门户端内会话的用户可调用，凭端内会话确定归属用户。
     * 门户登录的权威会话是内部应用会话而非 SSO 会话 Cookie，两者 TTL 独立，故按端内会话校验。
     *
     * @throws BusinessException 门户端内会话缺失或无效时抛出会话不存在
     */
    @PostMapping("/user/password")
    public ApiResult<Void> setPassword(@RequestBody SetPasswordReq request, HttpServletRequest httpRequest) {
        String sessionId = InternalAppSessionCookies.read(httpRequest, InternalAppEnd.PORTAL);
        if (sessionId == null) {
            throw new BusinessException(LoginErrors.SESSION_NOT_FOUND);
        }
        InternalAppSession session = loginClient.validateSession(InternalAppEnd.PORTAL, sessionId)
                .filter(candidate -> candidate.getUserId() != null)
                .orElseThrow(() -> new BusinessException(LoginErrors.SESSION_NOT_FOUND));
        portalPasswordService.setOrChangePassword(session.getUserId(), request.oldPassword(), request.newPassword());
        recordPasswordChanged(session.getUserId(), httpRequest);
        return ApiResult.ok(null);
    }

    /** 记录门户自助改密；整体兜底，审计失败不影响密码修改结果。 */
    private void recordPasswordChanged(Long userId, HttpServletRequest request) {
        try {
            if (auditRecorder == null) {
                return;
            }
            String userIdText = userId == null ? null : String.valueOf(userId);
            AuditEventCommand.Builder builder = AuditEventCommand.builder()
                    .category(AuditCategory.AUTHN)
                    .action(AuditActions.AUTHN_PASSWORD_CHANGE_COMPLETED)
                    .outcome(AuditOutcome.SUCCESS)
                    .actor(userId == null ? AuditActorType.ANONYMOUS : AuditActorType.USER, userIdText, null)
                    .target("USER", userIdText, null);
            AuditRequestContexts.apply(builder, request);
            auditRecorder.record(builder.build());
        } catch (Throwable e) {
            log.warn("Audit password change event ignored: exception={}", e.getClass().getSimpleName());
        }
    }
}
