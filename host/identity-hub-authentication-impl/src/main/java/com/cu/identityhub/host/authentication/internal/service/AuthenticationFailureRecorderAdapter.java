package com.cu.identityhub.host.authentication.internal.service;

import com.cu.identityhub.host.audit.AuditActions;
import com.cu.identityhub.host.audit.AuditActorType;
import com.cu.identityhub.host.audit.AuditCategory;
import com.cu.identityhub.host.audit.AuditEventCommand;
import com.cu.identityhub.host.audit.AuditOutcome;
import com.cu.identityhub.host.audit.AuditRecorder;
import com.cu.identityhub.host.userdirectory.LoginFailureService;
import com.cu.identityhub.plugin.authentication.core.host.AuthenticationFailureRecorder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 登录失败上报回调适配器：转发到用户目录的登录失败服务。
 * 上报通道异常只记类名日志并吞掉，计数故障永不改变本次认证的错误语义。
 *
 * @author kewen
 * @since 2026-12-12
 */
public class AuthenticationFailureRecorderAdapter implements AuthenticationFailureRecorder {

    /** 诊断日志；只记异常类名，不记用户标识与凭据信息。 */
    private static final Logger log = LoggerFactory.getLogger(AuthenticationFailureRecorderAdapter.class);

    /** 登录失败服务。 */
    private final LoginFailureService loginFailureService;

    /** 审计记录入口；裁剪装配下可为空。 */
    private final AuditRecorder auditRecorder;

    /**
     * 构造适配器。
     *
     * @param loginFailureService 登录失败服务
     * @param auditRecorder       审计记录入口，可为空
     */
    public AuthenticationFailureRecorderAdapter(LoginFailureService loginFailureService,
                                                AuditRecorder auditRecorder) {
        this.loginFailureService = loginFailureService;
        this.auditRecorder = auditRecorder;
    }

    @Override
    public void recordFailure(long userId) {
        try {
            if (loginFailureService.recordFailure(userId)) {
                recordAutoLock(userId);
            }
        } catch (RuntimeException e) {
            log.warn("Failed to record login failure: exception={}", e.getClass().getSimpleName());
        }
    }

    /** 记录自动锁定事件；审计失败不改变计数与锁定结果。 */
    private void recordAutoLock(long userId) {
        if (auditRecorder == null) {
            return;
        }
        String userIdText = String.valueOf(userId);
        auditRecorder.record(AuditEventCommand.builder()
                .category(AuditCategory.SESSION)
                .action(AuditActions.SESSION_AUTO_LOCKED)
                .outcome(AuditOutcome.SUCCESS)
                .actor(AuditActorType.SYSTEM, null, null)
                .target("USER", userIdText, null)
                .resultCode("ACCOUNT_AUTO_LOCKED")
                .build());
    }
}
