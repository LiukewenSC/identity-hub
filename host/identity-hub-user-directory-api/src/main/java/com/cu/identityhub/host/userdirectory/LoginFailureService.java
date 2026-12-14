package com.cu.identityhub.host.userdirectory;

/**
 * 登录失败计数与自动锁定服务：按策略窗口缓存累计第一步认证失败，
 * 达阈值写入账号锁定截止时间；认证成功时清零，管理员可解锁。
 *
 * @author kewen
 * @since 2026-12-12
 */
public interface LoginFailureService {

    /**
     * 记录一次可计数登录失败，必要时触发自动锁定。
     *
     * @param userId 本地用户数字 ID
     * @return 本次失败触发自动锁定时返回 true
     */
    boolean recordFailure(long userId);

    /**
     * 清空用户失败计数（认证成功时调用）。
     *
     * @param userId 本地用户数字 ID
     */
    void clearFailures(long userId);

    /**
     * 判断用户是否处于临时锁定期（截止时间未到）。
     *
     * @param userId 本地用户数字 ID
     * @return 锁定中返回 true
     */
    boolean isTemporarilyLocked(long userId);

    /**
     * 解除自动锁定：清除锁定截止时间并清空失败计数，不改变管理员锁定与启用状态。
     *
     * @param userId 本地用户数字 ID
     */
    void unlock(long userId);
}
