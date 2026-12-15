package com.cu.identityhub.host.userdirectory;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 用户目录对外暴露的只读身份视图：包含数字主键、稳定工号、身份字段和账号状态，
 * 刻意不包含密码哈希等凭据材料。
 *
 * @author kewen
 * @since 2026-12-06
 */
public final class UserView {

    /** 用户数字主键，只用于系统内部关联。 */
    @JsonLongString
    private final long id;

    /** 对外稳定工号。 */
    private final String employeeNo;

    /** 登录用户名。 */
    private final String username;

    /** 显示名，由昵称、姓名、用户名依次回退。 */
    private final String displayName;

    /** 邮箱。 */
    private final String email;

    /** 手机号。 */
    private final String phone;

    /** 是否启用。 */
    private final boolean enabled;

    /** 是否锁定。 */
    private final boolean locked;

    /** 是否归档。 */
    private final boolean archived;

    /** 头像文件 ID，无头像时为空。 */
    @JsonLongString
    private final Long avatarFileId;

    public UserView(long id, String employeeNo, String username, String displayName, String email,
                    String phone, boolean enabled, boolean locked, boolean archived, Long avatarFileId) {
        this.id = id;
        this.employeeNo = employeeNo;
        this.username = username;
        this.displayName = displayName;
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

    public String getDisplayName() {
        return displayName;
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
