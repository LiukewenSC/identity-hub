package com.cu.identityhub.host.authentication.internal.service;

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

    /**
     * 构造适配器。
     *
     * @param loginFailureService 登录失败服务
     */
    public AuthenticationFailureRecorderAdapter(LoginFailureService loginFailureService) {
        this.loginFailureService = loginFailureService;
    }

    @Override
    public void recordFailure(long userId) {
        try {
            loginFailureService.recordFailure(userId);
        } catch (RuntimeException e) {
            log.warn("Failed to record login failure: exception={}", e.getClass().getSimpleName());
        }
    }
}
