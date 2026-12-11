package com.cu.identityhub.plugin.authentication.oidc;

/**
 * 一次 OIDC 认证的服务端协议上下文，保存 state、nonce 与 PKCE code_verifier。
 *
 * @author kewen
 * @since 2026-12-05
 */
public class OidcAuthContext {

    /** 关联的认证轨迹 ID。 */
    private String traceId;

    /** OIDC 授权请求 state，用于定位并一次性消费本次上下文。 */
    private String state;

    /** OIDC 授权请求 nonce，用于验证 ID Token 与本次请求的绑定关系。 */
    private String nonce;

    /** PKCE code_verifier，交换授权码时原样提交给 IdP。 */
    private String codeVerifier;

    /** 创建时间，epoch 秒。 */
    private long createdAt;

    /** 过期时间，epoch 秒，与关联认证轨迹保持一致。 */
    private long expiresAt;

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    public String getState() {
        return state;
    }

    public void setState(String state) {
        this.state = state;
    }

    public String getNonce() {
        return nonce;
    }

    public void setNonce(String nonce) {
        this.nonce = nonce;
    }

    public String getCodeVerifier() {
        return codeVerifier;
    }

    public void setCodeVerifier(String codeVerifier) {
        this.codeVerifier = codeVerifier;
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
