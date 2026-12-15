package com.cu.identityhub.host.userdirectory.internal;

/**
 * 用户账号内部领域对象：只在 user-directory 模块内流转，不跨越模块边界，
 * 也不等同于 MyBatis 实体。
 *
 * @author kewen
 * @since 2026-12-06
 */
public final class UdUser {

    /** 内部数字 ID，仅模块内部关联使用。 */
    private final long id;

    /** 稳定工号，对外身份键。 */
    private final String employeeNo;

    /** 用户名，登录与展示使用。 */
    private final String username;

    /** 姓名。 */
    private final String name;

    /** 昵称，优先用于显示名。 */
    private final String nickName;

    /** 邮箱，可为空。 */
    private final String email;

    /** 手机号，可为空。 */
    private final String phone;

    /** 是否启用。 */
    private final boolean enabled;

    /** 是否被管理员锁定。 */
    private final boolean locked;

    /** 是否归档。 */
    private final boolean archived;

    /** 头像文件 ID，可为空。 */
    private final Long avatarFileId;

    public UdUser(long id, String employeeNo, String username, String name, String nickName, String email,
                  String phone, boolean enabled, boolean locked, boolean archived, Long avatarFileId) {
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
        this.avatarFileId = avatarFileId;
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

    public Long getAvatarFileId() {
        return avatarFileId;
    }
}
