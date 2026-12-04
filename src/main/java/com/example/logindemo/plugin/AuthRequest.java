package com.example.logindemo.plugin;

/**
 * Request object passed to InlineAuthenticationPlugin.authenticate()
 *
 * @author kewen
 * @since 2026-09-25
 */
public class AuthRequest {

    /** 本次认证轨迹 ID，插件据此更新 AuthTrace。 */
    private String traceId;

    /** 认证源业务标识。 */
    private String enterpriseAuthId;

    /** 用户名。 */
    private String username;

    /** 明文密码，仅在内存中传递。 */
    private String password;

    /** 发起登录的 OAuth2 客户端 ID；当前无插件读取，属预留字段。 */
    private String clientId;

    public AuthRequest() {
    }

    public AuthRequest(String traceId, String enterpriseAuthId, String username, String password, String clientId) {
        this.traceId = traceId;
        this.enterpriseAuthId = enterpriseAuthId;
        this.username = username;
        this.password = password;
        this.clientId = clientId;
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    public String getEnterpriseAuthId() {
        return enterpriseAuthId;
    }

    public void setEnterpriseAuthId(String enterpriseAuthId) {
        this.enterpriseAuthId = enterpriseAuthId;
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
}
