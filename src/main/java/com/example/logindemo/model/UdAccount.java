package com.example.logindemo.model;

/**
 * 用户账号（UD Account）：密码认证的校验数据源，也是用户信息声明的数据源。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class UdAccount {

    /** 用户 UUID。 */
    private String uuid;

    /** 登录用户名。 */
    private String username;

    /** 密码哈希；密码插件在校验时比对。 */
    private String passwordHash;

    /** 显示名。 */
    private String displayName;

    /** 邮箱。 */
    private String email;

    /** 手机号。 */
    private String phone;

    /** 是否启用；未启用的账号不能登录。 */
    private boolean enabled;

    /** 是否锁定；锁定的账号不能登录。 */
    private boolean locked;

    /** 是否归档；归档的账号不能登录。 */
    private boolean archived;

    public UdAccount() {
    }

    public String getUuid() {
        return uuid;
    }

    public void setUuid(String uuid) {
        this.uuid = uuid;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isLocked() {
        return locked;
    }

    public void setLocked(boolean locked) {
        this.locked = locked;
    }

    public boolean isArchived() {
        return archived;
    }

    public void setArchived(boolean archived) {
        this.archived = archived;
    }
}
