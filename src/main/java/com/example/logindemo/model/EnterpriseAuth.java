package com.example.logindemo.model;

public class EnterpriseAuth {

    private String enterpriseAuthUuid;
    private String enterpriseAuthId;
    private String authId;
    private String name;
    private AuthType authType;
    private int securityLevel;
    private boolean enabled;
    private int displayOrder;

    public EnterpriseAuth() {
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

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public AuthType getAuthType() {
        return authType;
    }

    public void setAuthType(AuthType authType) {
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

    public int getDisplayOrder() {
        return displayOrder;
    }

    public void setDisplayOrder(int displayOrder) {
        this.displayOrder = displayOrder;
    }
}
