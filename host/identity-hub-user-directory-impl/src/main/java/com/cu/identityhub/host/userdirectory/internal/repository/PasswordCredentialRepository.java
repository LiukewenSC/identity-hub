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
     * 写入密码哈希；已有凭据时只更新密码和更新时间。
     *
     * @param userId       用户数字 ID
     * @param passwordHash 密码哈希
     */
    void upsertPassword(long userId, String passwordHash);

    /**
     * 写入凭据启用状态；已有凭据时只更新启用状态和更新时间。
     *
     * @param userId  用户数字 ID
     * @param enabled 是否启用
     */
    void upsertEnabled(long userId, boolean enabled);
}
