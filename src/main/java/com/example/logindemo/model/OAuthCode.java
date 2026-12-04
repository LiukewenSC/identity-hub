package com.example.logindemo.model;

/**
 * OAuth2 授权码：登录完成后由 OAuth2ApplicationPlugin 签发，SP 用它在
 * token 端点换取 Access Token；消费是一次性且原子的。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class OAuthCode {

    /** 授权码，格式 CO_ + 32 位无连字符 UUID。 */
    private String code;

    /** 授权码签发给的 OAuth2 客户端 ID。 */
    private String clientId;

    /** 授权码对应的用户 UUID。 */
    private String udAccountUuid;

    /** 签发时的回跳地址；换取 token 时与请求中的 redirect_uri 比对。 */
    private String redirectUri;

    /** SP 发起授权时的 state 原值；当前仅持久化，未随 token 返回，属预留字段。 */
    private String state;

    /** 签发时绑定的登录会话 ID；当前换取 token 的流程未读取，属预留字段。 */
    private String sessionId;

    /** 创建时间（epoch 秒）。 */
    private long createdAt;

    /** 过期时间（epoch 秒），由 AppProperties.oauthCodeTtlSeconds 计算。 */
    private long expiresAt;

    public OAuthCode() {
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getUdAccountUuid() {
        return udAccountUuid;
    }

    public void setUdAccountUuid(String udAccountUuid) {
        this.udAccountUuid = udAccountUuid;
    }

    public String getRedirectUri() {
        return redirectUri;
    }

    public void setRedirectUri(String redirectUri) {
        this.redirectUri = redirectUri;
    }

    public String getState() {
        return state;
    }

    public void setState(String state) {
        this.state = state;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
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
