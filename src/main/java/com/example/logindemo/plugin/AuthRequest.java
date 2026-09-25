package com.example.logindemo.plugin;

/**
 * Request object passed to InlineAuthenticationPlugin.authenticate()
 */
public class AuthRequest {

    private String traceId;
    private String enterpriseAuthId;
    private String username;
    private String password;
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
