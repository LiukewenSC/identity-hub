package com.cu.identityhub.plugin.authentication.smscode;

/**
 * 短信验证码挑战：与认证轨迹一对一绑定，保存验证码哈希、有效期与尝试次数。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SmsCodeChallenge {

    /** 认证轨迹 ID，同时作为挑战主键。 */
    private String traceId;

    /** 认证源实例 ID，用于按实例统计发送次数。 */
    private String authenticationPluginInstanceId;

    /** 验证码目标手机号，已规范化为用户目录存储格式。 */
    private String phone;

    /** 验证码哈希盐。 */
    private String codeSalt;

    /** 验证码哈希。 */
    private String codeHash;

    /** 已失败的尝试次数。 */
    private int attempts;

    /** 创建时间，epoch 秒。 */
    private long createdAt;

    /** 过期时间，epoch 秒。 */
    private long expiresAt;

    /** 最近一次发送时间，epoch 秒。 */
    private long lastSentAt;

    /** 消费时间，epoch 秒；未消费为 null。 */
    private Long consumedAt;

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    public String getAuthenticationPluginInstanceId() {
        return authenticationPluginInstanceId;
    }

    public void setAuthenticationPluginInstanceId(String authenticationPluginInstanceId) {
        this.authenticationPluginInstanceId = authenticationPluginInstanceId;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getCodeSalt() {
        return codeSalt;
    }

    public void setCodeSalt(String codeSalt) {
        this.codeSalt = codeSalt;
    }

    public String getCodeHash() {
        return codeHash;
    }

    public void setCodeHash(String codeHash) {
        this.codeHash = codeHash;
    }

    public int getAttempts() {
        return attempts;
    }

    public void setAttempts(int attempts) {
        this.attempts = attempts;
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

    public long getLastSentAt() {
        return lastSentAt;
    }

    public void setLastSentAt(long lastSentAt) {
        this.lastSentAt = lastSentAt;
    }

    public Long getConsumedAt() {
        return consumedAt;
    }

    public void setConsumedAt(Long consumedAt) {
        this.consumedAt = consumedAt;
    }
}
