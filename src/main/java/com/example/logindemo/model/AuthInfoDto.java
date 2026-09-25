package com.example.logindemo.model;

public class AuthInfoDto {

    private String name;
    private String enterpriseAuthUuid;
    private String enterpriseAuthId;
    private String authId;
    private String authType;
    private int securityLevel;
    private boolean enabled;
    private boolean autoLogin;

    public AuthInfoDto() {
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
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

    public String getAuthId() {
        return authId;
    }

    public void setAuthId(String authId) {
        this.authId = authId;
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
