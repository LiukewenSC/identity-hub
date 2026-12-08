package com.cu.sso.user.directory.internal;

/**
 * 用户账号内部领域对象：只在 user-directory 模块内流转，不跨越模块边界，
 * 也不等同于 MyBatis 实体。
 *
 * @author kewen
 * @since 2026-12-06
 */
public final class UdUser {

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

    public UdUser(long id, String employeeNo, String username, String name, String nickName, String email,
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

    public long getId() {
        return id;
    }

    public String getEmployeeNo() {
        return employeeNo;
    }

    public String getUsername() {
        return username;
    }

    public String getName() {
        return name;
    }

    public String getNickName() {
        return nickName;
    }

    /** 显示名按昵称、姓名、用户名依次回退，避免调用方各自实现。 */
    public String getDisplayName() {
        if (nickName != null && !nickName.isBlank()) {
            return nickName;
        }
        if (name != null && !name.isBlank()) {
            return name;
        }
        return username;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isLocked() {
        return locked;
    }

    public boolean isArchived() {
        return archived;
    }
}
