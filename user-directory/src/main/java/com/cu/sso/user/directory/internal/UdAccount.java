package com.cu.sso.user.directory.internal;

/**
 * 用户账号内部实体：只在 user-directory 内部流转，不跨越模块边界。
 *
 * @author kewen
 * @since 2026-12-06
 */
final class UdAccount {

    private final String uuid;
    private final String username;
    private final String passwordHash;
    private final String displayName;
    private final String email;
    private final String phone;
    private final boolean enabled;
    private final boolean locked;
    private final boolean archived;

    UdAccount(String uuid, String username, String passwordHash, String displayName, String email, String phone,
              boolean enabled, boolean locked, boolean archived) {
        this.uuid = uuid;
        this.username = username;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.email = email;
        this.phone = phone;
        this.enabled = enabled;
        this.locked = locked;
        this.archived = archived;
    }

    String getUuid() {
        return uuid;
    }

    String getUsername() {
        return username;
    }

    String getPasswordHash() {
        return passwordHash;
    }

    String getDisplayName() {
        return displayName;
    }

    String getEmail() {
        return email;
    }

    String getPhone() {
        return phone;
    }

    boolean isEnabled() {
        return enabled;
    }

    boolean isLocked() {
        return locked;
    }

    boolean isArchived() {
        return archived;
    }
}
