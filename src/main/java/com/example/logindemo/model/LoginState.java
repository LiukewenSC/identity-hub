package com.example.logindemo.model;

import java.util.List;

public class LoginState {

    private String loginStateId;
    private LoginStage stage;
    private String loginFlow;
    private String applicationId;
    private String applicationName;
    private String bindSessionId;
    private String udAccountUuid;
    private List<String> requireStep1Authns;
    private String step1AuthnSourceUuid;
    private boolean require2Fa;
    private List<String> requireStep2Authns;
    private String step2AuthnSourceUuid;
    private boolean requireSetPassword;
    private String requireSetPasswordReason;
    private String spCodePayload;
    private boolean checkApplicationPermission;
    private long createdAt;
    private long expiresAt;

    public LoginState() {
    }

    public String getLoginStateId() {
        return loginStateId;
    }

    public void setLoginStateId(String loginStateId) {
        this.loginStateId = loginStateId;
    }

    public LoginStage getStage() {
        return stage;
    }

    public void setStage(LoginStage stage) {
        this.stage = stage;
    }

    public String getLoginFlow() {
        return loginFlow;
    }

    public void setLoginFlow(String loginFlow) {
        this.loginFlow = loginFlow;
    }

    public String getApplicationId() {
        return applicationId;
    }

    public void setApplicationId(String applicationId) {
        this.applicationId = applicationId;
    }

    public String getApplicationName() {
        return applicationName;
    }

    public void setApplicationName(String applicationName) {
        this.applicationName = applicationName;
    }

    public String getBindSessionId() {
        return bindSessionId;
    }

    public void setBindSessionId(String bindSessionId) {
        this.bindSessionId = bindSessionId;
    }

    public String getUdAccountUuid() {
        return udAccountUuid;
    }

    public void setUdAccountUuid(String udAccountUuid) {
        this.udAccountUuid = udAccountUuid;
    }

    public List<String> getRequireStep1Authns() {
        return requireStep1Authns;
    }

    public void setRequireStep1Authns(List<String> requireStep1Authns) {
        this.requireStep1Authns = requireStep1Authns;
    }

    public String getStep1AuthnSourceUuid() {
        return step1AuthnSourceUuid;
    }

    public void setStep1AuthnSourceUuid(String step1AuthnSourceUuid) {
        this.step1AuthnSourceUuid = step1AuthnSourceUuid;
    }

    public boolean isRequire2Fa() {
        return require2Fa;
    }

    public void setRequire2Fa(boolean require2Fa) {
        this.require2Fa = require2Fa;
    }

    public List<String> getRequireStep2Authns() {
        return requireStep2Authns;
    }

    public void setRequireStep2Authns(List<String> requireStep2Authns) {
        this.requireStep2Authns = requireStep2Authns;
    }

    public String getStep2AuthnSourceUuid() {
        return step2AuthnSourceUuid;
    }

    public void setStep2AuthnSourceUuid(String step2AuthnSourceUuid) {
        this.step2AuthnSourceUuid = step2AuthnSourceUuid;
    }

    public boolean isRequireSetPassword() {
        return requireSetPassword;
    }

    public void setRequireSetPassword(boolean requireSetPassword) {
        this.requireSetPassword = requireSetPassword;
    }

    public String getRequireSetPasswordReason() {
        return requireSetPasswordReason;
    }

    public void setRequireSetPasswordReason(String requireSetPasswordReason) {
        this.requireSetPasswordReason = requireSetPasswordReason;
    }

    public String getSpCodePayload() {
        return spCodePayload;
    }

    public void setSpCodePayload(String spCodePayload) {
        this.spCodePayload = spCodePayload;
    }

    public boolean isCheckApplicationPermission() {
        return checkApplicationPermission;
    }

    public void setCheckApplicationPermission(boolean checkApplicationPermission) {
        this.checkApplicationPermission = checkApplicationPermission;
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
