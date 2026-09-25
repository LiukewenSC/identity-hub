package com.example.logindemo.model;

import java.util.List;

public class LoginSession {

    private String sessionId;
    private String udAccountUuid;
    private String username;
    private List<String> finishAuthIds;
    private int securityLevel;
    private String firstLoginIp;
    private String lastLoginIp;
    private long firstLoginTime;
    private long lastLoginTime;
    private long touchTime;
    private long createdAt;
    private long expiresAt;

    public LoginSession() {
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getUdAccountUuid() {
        return udAccountUuid;
    }

    public void setUdAccountUuid(String udAccountUuid) {
        this.udAccountUuid = udAccountUuid;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public List<String> getFinishAuthIds() {
        return finishAuthIds;
    }

    public void setFinishAuthIds(List<String> finishAuthIds) {
        this.finishAuthIds = finishAuthIds;
    }

    public int getSecurityLevel() {
        return securityLevel;
    }

    public void setSecurityLevel(int securityLevel) {
        this.securityLevel = securityLevel;
    }

    public String getFirstLoginIp() {
        return firstLoginIp;
    }

    public void setFirstLoginIp(String firstLoginIp) {
        this.firstLoginIp = firstLoginIp;
    }

    public String getLastLoginIp() {
        return lastLoginIp;
    }

    public void setLastLoginIp(String lastLoginIp) {
        this.lastLoginIp = lastLoginIp;
    }

    public long getFirstLoginTime() {
        return firstLoginTime;
    }

    public void setFirstLoginTime(long firstLoginTime) {
        this.firstLoginTime = firstLoginTime;
    }

    public long getLastLoginTime() {
        return lastLoginTime;
    }

    public void setLastLoginTime(long lastLoginTime) {
        this.lastLoginTime = lastLoginTime;
    }

    public long getTouchTime() {
        return touchTime;
    }

    public void setTouchTime(long touchTime) {
        this.touchTime = touchTime;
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
