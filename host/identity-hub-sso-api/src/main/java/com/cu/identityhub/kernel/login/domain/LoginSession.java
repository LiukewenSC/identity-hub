package com.cu.identityhub.kernel.login.domain;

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

    /** 会话所属用户的数字 ID。 */
    private Long userId;

    /** 用户名快照，便于会话直接读取。 */
    private String username;

    /** 本次会话已完成的认证源 UUID 列表。 */
    private List<String> finishAuthIds;

    /**
     * 创建该会话的登录所完成的第一步认证源业务标识。
     * 与扁平的 finishAuthIds 列表分开记录，是因为 SSO 复用判定需要回答
     * "第一步用了哪个源"（第二步须排除同源），列表无法可靠区分步骤归属。
     */
    private String firstAuthnSourceId;

    /**
     * 创建该会话的登录所完成的第二步认证源业务标识，未完成第二步时为空。
     * 它是 SSO 复用时"是否还要补第二步"的唯一依据：为空表示会话只有第一步保证，
     * 访问要求第二步的应用必须 step-up；非空表示本会话已证明持有因子，可直接放行。
     */
    private String secondAuthnSourceId;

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

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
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

    public String getFirstAuthnSourceId() {
        return firstAuthnSourceId;
    }

    public void setFirstAuthnSourceId(String firstAuthnSourceId) {
        this.firstAuthnSourceId = firstAuthnSourceId;
    }

    public String getSecondAuthnSourceId() {
        return secondAuthnSourceId;
    }

    public void setSecondAuthnSourceId(String secondAuthnSourceId) {
        this.secondAuthnSourceId = secondAuthnSourceId;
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
