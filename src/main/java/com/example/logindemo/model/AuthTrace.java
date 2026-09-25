package com.example.logindemo.model;

public class AuthTrace {

    private String traceId;
    private String authId;
    private String enterpriseAuthUuid;
    private String enterpriseAuthId;
    private String loginStateId;
    private String redirectUri;
    private TraceStatus status;
    private String username;
    private String displayName;
    private String openId;
    private String userUuid;
    private boolean authSuccess;
    private long createdAt;
    private long expiresAt;

    public AuthTrace() {
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    public String getAuthId() {
        return authId;
    }

    public void setAuthId(String authId) {
        this.authId = authId;
    }

    public String getEnterpriseAuthUuid() {
        return enterpriseAuthUuid;
    }

    public void setEnterpriseAuthUuid(String enterpriseAuthUuid) {
        this.enterpriseAuthUuid = enterpriseAuthUuid;
    }

    public String getEnterpriseAuthId() {
        return enterpriseAuthId;
    }

    public void setEnterpriseAuthId(String enterpriseAuthId) {
        this.enterpriseAuthId = enterpriseAuthId;
    }

    public String getLoginStateId() {
        return loginStateId;
    }

    public void setLoginStateId(String loginStateId) {
        this.loginStateId = loginStateId;
    }

    public String getRedirectUri() {
        return redirectUri;
    }

    public void setRedirectUri(String redirectUri) {
        this.redirectUri = redirectUri;
    }

    public TraceStatus getStatus() {
        return status;
    }

    public void setStatus(TraceStatus status) {
        this.status = status;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getOpenId() {
        return openId;
    }

    public void setOpenId(String openId) {
        this.openId = openId;
    }

    public String getUserUuid() {
        return userUuid;
    }

    public void setUserUuid(String userUuid) {
        this.userUuid = userUuid;
    }

    public boolean isAuthSuccess() {
        return authSuccess;
    }

    public void setAuthSuccess(boolean authSuccess) {
        this.authSuccess = authSuccess;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public long getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(long expiresAt) {
        this.expiresAt = expiresAt;
    }
}
