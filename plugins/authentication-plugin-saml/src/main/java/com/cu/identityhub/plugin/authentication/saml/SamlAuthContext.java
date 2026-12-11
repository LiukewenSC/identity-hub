package com.cu.identityhub.plugin.authentication.saml;

/**
 * 一次 SAML 认证的私有协议上下文：把浏览器 RelayState、AuthnRequest ID
 * 与宿主认证轨迹绑定，供两阶段回调定位与校验。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SamlAuthContext {

    private String traceId;
    private String state;
    private String requestId;
    private long createdAt;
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

    public String getRequestId() {
        return requestId;
    }

    public void setRequestId(String requestId) {
        this.requestId = requestId;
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
