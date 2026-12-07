package com.cu.sso.application.oauth2.support;

/**
 * 一次性授权码记录：绑定应用协议、客户端、用户、回跳地址与插件私有协议数据。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class OAuth2AuthorizationCode {

    /** 授权码。 */
    private String code;

    /** 签发该授权码的应用插件标识。 */
    private String applicationPluginId;

    /** 客户端 ID。 */
    private String clientId;

    /** 用户 UUID。 */
    private String udAccountUuid;

    /** 回跳地址。 */
    private String redirectUri;

    /** OAuth2 state。 */
    private String state;

    /** 宿主登录会话 ID。 */
    private String sessionId;

    /** 插件私有协议数据 JSON，例如 OIDC nonce/scope。 */
    private String protocolData;

    /** 创建时间（epoch 秒）。 */
    private long createdAt;

    /** 过期时间（epoch 秒）。 */
    private long expiresAt;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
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

    public String getProtocolData() {
        return protocolData;
    }

    public void setProtocolData(String protocolData) {
        this.protocolData = protocolData;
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
