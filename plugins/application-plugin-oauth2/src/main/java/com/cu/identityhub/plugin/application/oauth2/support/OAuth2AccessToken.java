package com.cu.identityhub.plugin.application.oauth2.support;

/**
 * access token 记录：绑定应用插件、客户端与用户，并带有效期。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class OAuth2AccessToken {

    /** access token。 */
    private String token;

    /** 签发该 token 的应用插件标识。 */
    private String applicationPluginId;

    /** 客户端 ID。 */
    private String clientId;

    /** 用户数字 ID。 */
    private long userId;

    /** 授权 scope。 */
    private String scope;

    /** 创建时间（epoch 秒）。 */
    private long createdAt;

    /** 过期时间（epoch 秒）。 */
    private long expiresAt;

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public String getApplicationPluginId() {
        return applicationPluginId;
    }

    public void setApplicationPluginId(String applicationPluginId) {
        this.applicationPluginId = applicationPluginId;
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public long getUserId() {
        return userId;
    }

    public void setUserId(long userId) {
        this.userId = userId;
    }

    public String getScope() {
        return scope;
    }

    public void setScope(String scope) {
        this.scope = scope;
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
