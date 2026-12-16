package com.cu.identityhub.plugin.application.saml;

import java.time.Instant;

/**
 * 插件解析后的 SAML 授权上下文：SP 发起时来自 AuthnRequest，IdP 发起时来自应用配置。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class SamlAuthnRequest {

    /** AuthnRequest ID；IdP 发起时为 null。 */
    private final String requestId;

    /** SP entityID。 */
    private final String issuer;

    /** AuthnRequest Destination；IdP 发起时为 null。 */
    private final String destination;

    /** 本次登录使用的 ACS。 */
    private final String acsUrl;

    /** AuthnRequest 请求的响应绑定；IdP 发起时为 null。 */
    private final String protocolBinding;

    /** SP 原样带回的 RelayState；可能为空。 */
    private final String relayState;

    /** SP 在 NameIDPolicy 中请求的格式；可能为空。 */
    private final String requestedNameIdFormat;

    /** AuthnRequest 的签发时间；IdP 发起时为 null。 */
    private final Instant issueInstant;

    /** 是否为 IdP 直接发起。 */
    private final boolean idpInitiated;

    /** 请求签名是否已用配置证书验签通过；无签名或未验签时为 false（插件内部信任标记，不进 SPI）。 */
    private final boolean signatureVerified;

    public SamlAuthnRequest(String requestId,
                            String issuer,
                            String destination,
                            String acsUrl,
                            String protocolBinding,
                            String relayState,
                            String requestedNameIdFormat,
                            Instant issueInstant,
                            boolean idpInitiated,
                            boolean signatureVerified) {
        this.requestId = requestId;
        this.issuer = issuer;
        this.destination = destination;
        this.acsUrl = acsUrl;
        this.protocolBinding = protocolBinding;
        this.relayState = relayState;
        this.requestedNameIdFormat = requestedNameIdFormat;
        this.issueInstant = issueInstant;
        this.idpInitiated = idpInitiated;
        this.signatureVerified = signatureVerified;
    }

    /** 返回 AuthnRequest ID；IdP 发起时为 null。 */
    public String getRequestId() {
        return requestId;
    }

    /** 返回 SP entityID。 */
    public String getIssuer() {
        return issuer;
    }

    /** 返回 AuthnRequest Destination；IdP 发起时为 null。 */
    public String getDestination() {
        return destination;
    }

    /** 返回本次登录使用的 ACS。 */
    public String getAcsUrl() {
        return acsUrl;
    }

    /** 返回 AuthnRequest 请求的响应绑定；IdP 发起时为 null。 */
    public String getProtocolBinding() {
        return protocolBinding;
    }

    /** 返回 RelayState；可能为空。 */
    public String getRelayState() {
        return relayState;
    }

    /** 返回 SP 请求的 NameID 格式；可能为空。 */
    public String getRequestedNameIdFormat() {
        return requestedNameIdFormat;
    }

    /** 返回 AuthnRequest 签发时间；IdP 发起时为 null。 */
    public Instant getIssueInstant() {
        return issueInstant;
    }

    /** 返回是否为 IdP 直接发起。 */
    public boolean isIdpInitiated() {
        return idpInitiated;
    }

    /** 返回请求签名是否已验签通过。 */
    public boolean isSignatureVerified() {
        return signatureVerified;
    }
}
