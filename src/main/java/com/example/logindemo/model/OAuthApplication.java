package com.example.logindemo.model;

/**
 * OAuth2 应用注册信息：SSO 发起时按 applicationId 加载以确定目标应用，
 * 换取 token 时按 clientId/clientSecret 校验客户端身份。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class OAuthApplication {

    /** 应用 ID（业务主键）。 */
    private String applicationId;

    /** 应用名称。 */
    private String applicationName;

    /** OAuth2 客户端 ID。 */
    private String clientId;

    /** OAuth2 客户端密钥；Demo 明文存储。 */
    private String clientSecret;

    /** 应用注册的回调地址；当前 Demo 未读取该字段（回跳地址来自 sp_code 载荷），仅随实体持久化。 */
    private String redirectUri;

    /** 创建时间（epoch 秒）。 */
    private long createdAt;

    public OAuthApplication() {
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

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getClientSecret() {
        return clientSecret;
    }

    public void setClientSecret(String clientSecret) {
        this.clientSecret = clientSecret;
    }

    public String getRedirectUri() {
        return redirectUri;
    }

    public void setRedirectUri(String redirectUri) {
        this.redirectUri = redirectUri;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }
}
