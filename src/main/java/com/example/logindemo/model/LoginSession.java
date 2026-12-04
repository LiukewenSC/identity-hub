package com.example.logindemo.model;

import java.util.List;

/**
 * 已登录会话（跨应用 SSO 复用）：LoginFlowEngine 在 LOGIN_COMPLETE 阶段
 * 创建或复用该会话，并通过会话 cookie 维持登录状态。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class LoginSession {

    /** 登录会话 ID，格式 SS_ + 32 位无连字符 UUID；写入会话 cookie。 */
    private String sessionId;

    /** 会话所属用户的 UUID。 */
    private String udAccountUuid;

    /** 用户名快照，便于会话直接读取。 */
    private String username;

    /** 本次会话已完成的认证源 UUID 列表。 */
    private List<String> finishAuthIds;

    /** 会话安全等级；当前 Demo 固定写入 5，未参与任何判定。 */
    private int securityLevel;

    /** 首次登录 IP（优先取 X-Forwarded-For 首个地址，否则取 remoteAddr）。 */
    private String firstLoginIp;

    /** 最近登录 IP。 */
    private String lastLoginIp;

    /** 首次登录时间（epoch 秒）。 */
    private long firstLoginTime;

    /** 最近登录时间（epoch 秒）。 */
    private long lastLoginTime;

    /** 最近活跃时间（epoch 秒）；会话续期时刷新。 */
    private long touchTime;

    /** 创建时间（epoch 秒）。 */
    private long createdAt;

    /** 过期时间（epoch 秒），由 AppProperties.sessionTtlSeconds 计算，续期时顺延。 */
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
