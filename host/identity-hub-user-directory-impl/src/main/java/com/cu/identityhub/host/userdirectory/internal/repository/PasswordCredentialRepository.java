package com.cu.identityhub.host.userdirectory.internal.repository;

import com.cu.identityhub.host.userdirectory.internal.repository.PasswordCredentialStore;

/**
 * 密码凭据仓储：读取视图供密码插件使用，写入方法只接收哈希和状态，
 * 不向业务层暴露 MyBatis 实体。
 *
 * @author kewen
 * @since 2026-12-09
 */
public interface PasswordCredentialRepository extends PasswordCredentialStore {

    /**
     * 判断用户是否存在。
     *
     * @param userId 用户数字 ID
     * @return 是否存在
     */
    boolean userExists(long userId);

    /**
     * 写入密码哈希与过期时间；已有凭据时只更新密码、过期时间和更新时间。
     *
     * @param userId             用户数字 ID
     * @param passwordHash       密码哈希
     * @param passwordExpiredTime 密码过期时间（epoch 秒），为空表示不过期
     */
    void upsertPassword(long userId, String passwordHash, Long passwordExpiredTime);

    /**
     * 写入凭据启用状态；已有凭据时只更新启用状态和更新时间。
     *
     * @param userId  用户数字 ID
     * @param enabled 是否启用
     */
    void upsertEnabled(long userId, boolean enabled);

    /**
     * 写入账号锁定截止时间；为空表示解除自动锁定，不改变密码与启用状态。
     *
     * @param userId               用户数字 ID
     * @param accountLockedDeadline 锁定截止时间（epoch 秒），可空
     */
    void updateAccountLockedDeadline(long userId, Long accountLockedDeadline);
}
