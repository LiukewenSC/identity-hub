package com.cu.sso.server.controller.dto;

/**
 * 内联密码认证请求体。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class ValidatePasswordRequest {

    /** 本次认证轨迹 ID。 */
    private String traceId;

    /** 用户名。 */
    private String username;

    /** 明文密码。 */
    private String password;

    /** 发起登录的 OAuth2 客户端 ID；透传给插件，当前无插件读取。 */
    private String clientId;

    /** 认证源业务标识；当前接口以路径变量为准，该字段未被读取。 */
    private String authenticationPluginInstanceId;

    public ValidatePasswordRequest() {
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getAuthenticationPluginInstanceId() {
        return authenticationPluginInstanceId;
    }

    public void setAuthenticationPluginInstanceId(String authenticationPluginInstanceId) {
        this.authenticationPluginInstanceId = authenticationPluginInstanceId;
    }
}
