package com.cu.identityhub.plugin.authentication.core.host;

/**
 * 宿主提供的登录失败上报回调：插件在已定位本地用户且发生可计数的凭据失败时上报，
 * 宿主据此累计失败次数并在达阈值时锁定账号；本回调不返回结论，不改变本次认证的错误语义。
 *
 * @author kewen
 * @since 2026-12-12
 */
public interface AuthenticationFailureRecorder {

    /**
     * 上报一次可计数的登录失败。
     *
     * @param userId 本地用户数字 ID
     */
    void recordFailure(long userId);
}
