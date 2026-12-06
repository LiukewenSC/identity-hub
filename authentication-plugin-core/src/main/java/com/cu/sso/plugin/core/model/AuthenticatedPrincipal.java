package com.cu.sso.plugin.core.model;

/**
 * 认证产出的本地账号引用：跨插件边界只传递身份标识，
 * 不携带口令散列与账号启停状态等宿主内部字段。
 *
 * @author kewen
 * @since 2026-12-06
 */
public final class AuthenticatedPrincipal {

    /** 本地账号 UUID。 */
    private final String uuid;

    /** 登录用户名。 */
    private final String username;

    /** 显示名。 */
    private final String displayName;

    public AuthenticatedPrincipal(String uuid, String username, String displayName) {
        this.uuid = uuid;
        this.username = username;
        this.displayName = displayName;
    }

    public String getUuid() {
        return uuid;
    }

    public String getUsername() {
        return username;
    }

    public String getDisplayName() {
        return displayName;
    }
}
