package com.cu.identityhub.host.userdirectory;

/**
 * 密码凭据视图：只携带密码插件校验所需的用户数字 ID、密码哈希和凭据启用状态，
 * 不得进入通用用户视图、认证结果或登录会话。
 *
 * @author kewen
 * @since 2026-12-06
 */
public final class PasswordCredential {

    /** 凭据所属用户数字 ID。 */
    private final long userId;

    /** 密码哈希；用户未设置密码时为空。 */
    private final String passwordHash;

    /** 凭据是否启用。 */
    private final boolean enabled;

    public PasswordCredential(long userId, String passwordHash, boolean enabled) {
        this.userId = userId;
        this.passwordHash = passwordHash;
        this.enabled = enabled;
    }

    public long getUserId() {
        return userId;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public boolean isEnabled() {
        return enabled;
    }
}
