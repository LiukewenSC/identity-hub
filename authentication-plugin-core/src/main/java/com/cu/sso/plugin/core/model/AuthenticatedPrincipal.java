package com.cu.sso.plugin.core.model;

/**
 * 认证产出的本地账号引用：跨插件边界传递数字用户 ID、工号、用户名和显示名，
 * 不携带口令散列与账号启停状态等宿主内部字段。
 *
 * @author kewen
 * @since 2026-12-06
 */
public final class AuthenticatedPrincipal {

    /** 本地用户数字 ID。 */
    private final long userId;

    /** 对外稳定工号。 */
    private final String employeeNo;

    /** 登录用户名。 */
    private final String username;

    /** 显示名。 */
    private final String displayName;

    public AuthenticatedPrincipal(long userId, String employeeNo, String username, String displayName) {
        this.userId = userId;
        this.employeeNo = employeeNo;
        this.username = username;
        this.displayName = displayName;
    }

    public long getUserId() {
        return userId;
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
}
