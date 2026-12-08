package com.cu.sso.user.directory.internal;

/**
 * 用户账号内部实体：只在 user-directory 内部流转，不跨越模块边界。
 *
 * @author kewen
 * @since 2026-12-06
 */
final class UdUser {

    private final long id;
    private final String employeeNo;
    private final String username;
    private final String name;
    private final String nickName;
    private final String email;
    private final String phone;
    private final boolean enabled;
    private final boolean locked;
    private final boolean archived;

    UdUser(long id, String employeeNo, String username, String name, String nickName, String email,
           String phone, boolean enabled, boolean locked, boolean archived) {
        this.id = id;
        this.employeeNo = employeeNo;
        this.username = username;
        this.name = name;
        this.nickName = nickName;
        this.email = email;
        this.phone = phone;
        this.enabled = enabled;
        this.locked = locked;
        this.archived = archived;
    }

    long getId() {
        return id;
    }

    String getEmployeeNo() {
        return employeeNo;
    }

    String getUsername() {
        return username;
    }

    String getName() {
        return name;
    }

    String getNickName() {
        return nickName;
    }

    /** 显示名按昵称、姓名、用户名依次回退，避免调用方各自实现。 */
    String getDisplayName() {
        if (nickName != null && !nickName.isBlank()) {
            return nickName;
        }
        if (name != null && !name.isBlank()) {
            return name;
        }
        return username;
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
