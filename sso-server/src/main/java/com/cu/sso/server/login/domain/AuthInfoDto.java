package com.cu.sso.server.login.domain;

/**
 * 认证源列表项：list_first_authns 返回给前端渲染认证方式选择。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class AuthInfoDto {

    /** 认证源展示名称。 */
    private String name;

    /** 认证源 UUID。 */
    private String authenticationPluginInstanceUuid;

    /** 认证源业务标识。 */
    private String authenticationPluginInstanceId;

    /** 认证插件 ID。 */
    private String authenticationPluginId;

    /** 交互类型字符串：INLINE 或 REDIRECT。 */
    private String authType;

    /** 认证源安全等级。 */
    private int securityLevel;

    /** 是否启用。 */
    private boolean enabled;

    /** 是否自动登录；当前列表接口固定返回 false。 */
    private boolean autoLogin;

    public AuthInfoDto() {
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getAuthenticationPluginInstanceUuid() {
        return authenticationPluginInstanceUuid;
    }

    public void setAuthenticationPluginInstanceUuid(String authenticationPluginInstanceUuid) {
        this.authenticationPluginInstanceUuid = authenticationPluginInstanceUuid;
    }

    public String getAuthenticationPluginInstanceId() {
        return authenticationPluginInstanceId;
    }

    public void setAuthenticationPluginInstanceId(String authenticationPluginInstanceId) {
        this.authenticationPluginInstanceId = authenticationPluginInstanceId;
    }

    public String getAuthenticationPluginId() {
        return authenticationPluginId;
    }

    public void setAuthenticationPluginId(String authenticationPluginId) {
        this.authenticationPluginId = authenticationPluginId;
    }

    public String getAuthType() {
        return authType;
    }

    public void setAuthType(String authType) {
        this.authType = authType;
    }

    public int getSecurityLevel() {
        return securityLevel;
    }

    public void setSecurityLevel(int securityLevel) {
        this.securityLevel = securityLevel;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isAutoLogin() {
        return autoLogin;
    }

    public void setAutoLogin(boolean autoLogin) {
        this.autoLogin = autoLogin;
    }
}
