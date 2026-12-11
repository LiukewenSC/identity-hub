package com.cu.identityhub.plugin.authentication.saml;

import org.opensaml.saml.common.SAMLVersion;
import org.opensaml.saml.common.xml.SAMLConstants;
import org.opensaml.saml.saml2.core.AuthnRequest;
import org.opensaml.saml.saml2.core.Issuer;
import org.opensaml.saml.saml2.core.NameIDPolicy;
import org.opensaml.saml.saml2.core.impl.AuthnRequestBuilder;
import org.opensaml.saml.saml2.core.impl.IssuerBuilder;
import org.opensaml.saml.saml2.core.impl.NameIDPolicyBuilder;

import java.time.Instant;

/**
 * SAML AuthnRequest 构造器：构造 Redirect binding 所需的压缩 Base64 请求。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SamlAuthnRequestBuilder {

    /** 返回指向 IdP SSO 端点、携带 SAMLRequest 与 RelayState 的跳转地址。 */
    public String build(SamlPluginConfig config, SamlAuthContext context) {
        SamlOpenSamlBootstrap.initialize();

        AuthnRequest request = new AuthnRequestBuilder().buildObject();
        request.setID(context.getRequestId());
        request.setIssueInstant(Instant.now());
        request.setVersion(SAMLVersion.VERSION_20);
        request.setDestination(config.getIdpSsoUrl());
        request.setAssertionConsumerServiceURL(config.getAcsUrl());
        request.setProtocolBinding(SAMLConstants.SAML2_POST_BINDING_URI);

        Issuer issuer = new IssuerBuilder().buildObject();
        issuer.setValue(config.getSpEntityId());
        request.setIssuer(issuer);

        NameIDPolicy nameIdPolicy = new NameIDPolicyBuilder().buildObject();
        nameIdPolicy.setFormat(config.getNameIdFormat());
        nameIdPolicy.setAllowCreate(true);
        request.setNameIDPolicy(nameIdPolicy);

        String encodedRequest = java.net.URLEncoder.encode(
                SamlXmlSupport.deflateAndBase64Encode(SamlXmlSupport.marshallToString(request)),
                java.nio.charset.StandardCharsets.UTF_8);
        String encodedRelayState = java.net.URLEncoder.encode(
                context.getState(), java.nio.charset.StandardCharsets.UTF_8);
        String separator = config.getIdpSsoUrl().contains("?") ? "&" : "?";
        return config.getIdpSsoUrl() + separator
                + "SAMLRequest=" + encodedRequest
                + "&RelayState=" + encodedRelayState;
    }
}
