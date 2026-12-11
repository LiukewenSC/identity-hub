package com.cu.identityhub.kernel.internalclient;

/**
 * 内部应用端内会话：换码验签通过后建立，按端隔离存储于统一缓存，仅保留定位登录人所需字段。
 *
 * @author kewen
 * @since 2026-12-11
 */
public class InternalAppSession {

    /** 会话 ID（`IAS_` 前缀），Cookie 中只保存此值。 */
    private String sessionId;

    /** 所属登录端名（ADMIN/PORTAL）。 */
    private String end;

    /** 本地数字用户 ID；按工号解析不到时为空。 */
    private Long userId;

    /** 登录人 subject（即工号）。 */
    private String sub;

    /** 登录人展示名。 */
    private String name;

    /** 登录人邮箱；令牌未携带时为空。 */
    private String email;

    /**
     * 换码得到的 id_token 原文，仅服务端暂存供登出时作 id_token_hint 使用。
     * 它是短期身份令牌而非访问凭证：禁止进入任何响应 DTO、日志或异常消息，登出拼地址后随会话一并删除。
     */
    private String idTokenHint;

    /** 创建时间（epoch 秒）。 */
    private long createdAt;

    /** 过期时间（epoch 秒，绝对过期）。 */
    private long expiresAt;

    /**
     * 返回会话 ID。
     *
     * @return 会话 ID
     */
    public String getSessionId() {
        return sessionId;
    }

    /**
     * 设置会话 ID。
     *
     * @param sessionId 会话 ID
     */
    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    /**
     * 返回所属登录端名。
     *
     * @return 端名
     */
    public String getEnd() {
        return end;
    }

    /**
     * 设置所属登录端名。
     *
     * @param end 端名
     */
    public void setEnd(String end) {
        this.end = end;
    }

    /**
     * 返回本地数字用户 ID。
     *
     * @return 用户 ID，可为空
     */
    public Long getUserId() {
        return userId;
    }

    /**
     * 设置本地数字用户 ID。
     *
     * @param userId 用户 ID
     */
    public void setUserId(Long userId) {
        this.userId = userId;
    }

    /**
     * 返回登录人 subject。
     *
     * @return subject
     */
    public String getSub() {
        return sub;
    }

    /**
     * 设置登录人 subject。
     *
     * @param sub subject
     */
    public void setSub(String sub) {
        this.sub = sub;
    }

    /**
     * 返回登录人展示名。
     *
     * @return 展示名
     */
    public String getName() {
        return name;
    }

    /**
     * 设置登录人展示名。
     *
     * @param name 展示名
     */
    public void setName(String name) {
        this.name = name;
    }

    /**
     * 返回登录人邮箱。
     *
     * @return 邮箱，可为空
     */
    public String getEmail() {
        return email;
    }

    /**
     * 设置登录人邮箱。
     *
     * @param email 邮箱
     */
    public void setEmail(String email) {
        this.email = email;
    }

    /**
     * 返回创建时间（epoch 秒）。
     *
     * @return 创建时间
     */
    public long getCreatedAt() {
        return createdAt;
    }

    /**
     * 设置创建时间（epoch 秒）。
     *
     * @param createdAt 创建时间
     */
    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    /**
     * 返回过期时间（epoch 秒）。
     *
     * @return 过期时间
     */
    public long getExpiresAt() {
        return expiresAt;
    }

    /**
     * 设置过期时间（epoch 秒）。
     *
     * @param expiresAt 过期时间
     */
    public void setExpiresAt(long expiresAt) {
        this.expiresAt = expiresAt;
    }

    /**
     * 返回登出用 id_token_hint 暂存（仅服务端使用）。
     *
     * @return id_token 原文；存量会话或未暂存时为空
     */
    public String getIdTokenHint() {
        return idTokenHint;
    }

    /**
     * 设置登出用 id_token_hint 暂存。
     *
     * @param idTokenHint id_token 原文（调用方保证不经响应与日志输出）
     */
    public void setIdTokenHint(String idTokenHint) {
        this.idTokenHint = idTokenHint;
    }
}
