package com.cu.sso.application.core.model;

/**
 * 应用插件生成用户声明所需的本地账号只读视图。
 * 视图不包含口令散列与账号状态等宿主内部字段。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class ApplicationUserView {

    /** 用户 UUID。 */
    private final String uuid;

    /** 登录用户名。 */
    private final String username;

    /** 显示名。 */
    private final String displayName;

    /** 邮箱。 */
    private final String email;

    /** 手机号。 */
    private final String phone;

    public ApplicationUserView(String uuid, String username, String displayName, String email, String phone) {
        this.uuid = uuid;
        this.username = username;
        this.displayName = displayName;
        this.email = email;
        this.phone = phone;
    }

    /** 返回用户 UUID。 */
    public String getUuid() {
        return uuid;
    }

    /** 返回登录用户名。 */
    public String getUsername() {
        return username;
    }

    /** 返回显示名。 */
    public String getDisplayName() {
        return displayName;
    }

    /** 返回邮箱。 */
    public String getEmail() {
        return email;
    }

    /** 返回手机号。 */
    public String getPhone() {
        return phone;
    }
}
