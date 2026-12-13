package com.cu.identityhub.host.userdirectory;

/**
 * 密码凭据视图：只携带口令校验所需的用户数字 ID、密码哈希、凭据启用状态与过期时间，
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

    /** 密码过期时间（epoch 秒），为空表示未设置过期时间；只供宿主过期判定使用。 */
    private final Long passwordExpiredTime;

    /** 账号锁定截止时间（epoch 秒），为空表示未锁定；只供宿主锁定判定使用。 */
    private final Long accountLockedDeadline;

    public PasswordCredential(long userId, String passwordHash, boolean enabled) {
        this(userId, passwordHash, enabled, null, null);
    }

    public PasswordCredential(long userId, String passwordHash, boolean enabled, Long passwordExpiredTime) {
        this(userId, passwordHash, enabled, passwordExpiredTime, null);
    }

    public PasswordCredential(long userId, String passwordHash, boolean enabled,
                              Long passwordExpiredTime, Long accountLockedDeadline) {
        this.userId = userId;
        this.passwordHash = passwordHash;
        this.enabled = enabled;
        this.passwordExpiredTime = passwordExpiredTime;
        this.accountLockedDeadline = accountLockedDeadline;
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

    public Long getPasswordExpiredTime() {
        return passwordExpiredTime;
    }

    public Long getAccountLockedDeadline() {
        return accountLockedDeadline;
    }
}
