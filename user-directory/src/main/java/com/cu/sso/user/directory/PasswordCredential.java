package com.cu.sso.user.directory;

/**
 * 密码凭据视图：只携带密码插件校验所需的用户 UUID 与密码哈希，
 * 不得进入通用用户视图、认证结果或登录会话。
 *
 * @author kewen
 * @since 2026-12-06
 */
public final class PasswordCredential {

    /** 凭据所属用户 UUID。 */
    private final String userUuid;

    /** 密码哈希。 */
    private final String passwordHash;

    public PasswordCredential(String userUuid, String passwordHash) {
        this.userUuid = userUuid;
        this.passwordHash = passwordHash;
    }

    public String getUserUuid() {
        return userUuid;
    }

    public String getPasswordHash() {
        return passwordHash;
    }
}
