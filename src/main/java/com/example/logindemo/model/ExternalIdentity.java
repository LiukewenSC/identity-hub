package com.example.logindemo.model;

/**
 * 外部身份提供方主体与本地账号的显式绑定。
 *
 * @author kewen
 * @since 2026-12-05
 */
public class ExternalIdentity {

    /** 绑定记录 ID。 */
    private String id;

    /** 认证插件 ID，用于区分 OIDC、SAML 等认证来源。 */
    private String authId;

    /** 外部身份提供方 issuer，OIDC 中来自 Discovery 与 ID Token。 */
    private String issuer;

    /** 外部主体标识，OIDC 中为 ID Token 的 sub，SAML 中为 NameID。 */
    private String sub;

    /** 绑定的本地账号 UUID。 */
    private String userUuid;

    /** 绑定创建时间，epoch 秒。 */
    private long createdAt;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getAuthId() {
        return authId;
    }

    public void setAuthId(String authId) {
        this.authId = authId;
    }

    public String getIssuer() {
        return issuer;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }

    public String getSub() {
        return sub;
    }

    public void setSub(String sub) {
        this.sub = sub;
    }

    public String getUserUuid() {
        return userUuid;
    }

    public void setUserUuid(String userUuid) {
        this.userUuid = userUuid;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }
}
