package com.cu.identityhub.plugin.application.saml;

import java.time.Instant;

/**
 * 插件校验后的 SAML 登出请求上下文：SP 发起 LogoutRequest 并完成协议校验后的材料，
 * 供归属判定与 LogoutResponse 回填（InResponseTo、RelayState）使用。
 *
 * @author kewen
 * @since 2026-12-12
 */
public final class SamlLogoutRequest {

    /** 请求绑定：HTTP-Redirect（GET）或 HTTP-POST（POST），响应须用同绑定回送。 */
    public enum Binding {
        /** HTTP-Redirect 绑定。 */
        REDIRECT,
        /** HTTP-POST 绑定。 */
        POST
    }

    /** LogoutRequest ID（LogoutResponse 的 InResponseTo）。 */
    private final String requestId;

    /** SP entityID（LogoutRequest 的 Issuer）。 */
    private final String issuer;

    /** LogoutRequest Destination；SP 未携带时为空。 */
    private final String destination;

    /** SP 原样带回的 RelayState；可能为空。 */
    private final String relayState;

    /** 请求所指的 NameID 值；SessionIndex 路径下可能为空。 */
    private final String nameIdValue;

    /** NameID 格式；未携带 NameID 或格式时为空。 */
    private final String nameIdFormat;

    /** 请求所指的会话索引（断言 SessionIndex）；未携带时为空。 */
    private final String sessionIndex;

    /** 请求过期时间；未携带时为空。 */
    private final Instant notOnOrAfter;

    /** 请求实际绑定。 */
    private final Binding binding;

    /** 请求签名是否已用配置证书验签通过；无签名或未验签时为 false（插件内部信任标记，不进 SPI）。 */
    private final boolean signatureVerified;

    public SamlLogoutRequest(String requestId,
                             String issuer,
                             String destination,
                             String relayState,
                             String nameIdValue,
                             String nameIdFormat,
                             String sessionIndex,
                             Instant notOnOrAfter,
                             Binding binding,
                             boolean signatureVerified) {
        this.requestId = requestId;
        this.issuer = issuer;
        this.destination = destination;
        this.relayState = relayState;
        this.nameIdValue = nameIdValue;
        this.nameIdFormat = nameIdFormat;
        this.sessionIndex = sessionIndex;
        this.notOnOrAfter = notOnOrAfter;
        this.binding = binding;
        this.signatureVerified = signatureVerified;
    }

    /** 返回 LogoutRequest ID。 */
    public String getRequestId() {
        return requestId;
    }

    /** 返回 SP entityID。 */
    public String getIssuer() {
        return issuer;
    }

    /** 返回 LogoutRequest Destination；未携带时为空。 */
    public String getDestination() {
        return destination;
    }

    /** 返回 RelayState；可能为空。 */
    public String getRelayState() {
        return relayState;
    }

    /** 返回 NameID 值；可能为空。 */
    public String getNameIdValue() {
        return nameIdValue;
    }

    /** 返回 NameID 格式；可能为空。 */
    public String getNameIdFormat() {
        return nameIdFormat;
    }

    /** 返回会话索引；未携带时为空。 */
    public String getSessionIndex() {
        return sessionIndex;
    }

    /** 返回请求过期时间；未携带时为空。 */
    public Instant getNotOnOrAfter() {
        return notOnOrAfter;
    }

    /** 返回请求实际绑定。 */
    public Binding getBinding() {
        return binding;
    }

    /** 返回请求签名是否已验签通过。 */
    public boolean isSignatureVerified() {
        return signatureVerified;
    }
}
