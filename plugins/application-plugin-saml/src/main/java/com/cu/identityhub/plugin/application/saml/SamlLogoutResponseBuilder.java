package com.cu.identityhub.plugin.application.saml;

import java.time.Instant;
import java.util.UUID;
import org.opensaml.core.xml.config.XMLObjectProviderRegistrySupport;
import org.opensaml.core.xml.io.Marshaller;
import org.opensaml.saml.common.SAMLVersion;
import org.opensaml.saml.common.SignableSAMLObject;
import org.opensaml.saml.saml2.core.Issuer;
import org.opensaml.saml.saml2.core.LogoutResponse;
import org.opensaml.saml.saml2.core.Status;
import org.opensaml.saml.saml2.core.StatusCode;
import org.opensaml.saml.saml2.core.impl.IssuerBuilder;
import org.opensaml.saml.saml2.core.impl.LogoutResponseBuilder;
import org.opensaml.saml.saml2.core.impl.StatusBuilder;
import org.opensaml.saml.saml2.core.impl.StatusCodeBuilder;
import org.opensaml.security.credential.BasicCredential;
import org.opensaml.xmlsec.signature.KeyInfo;
import org.opensaml.xmlsec.signature.Signature;
import org.opensaml.xmlsec.signature.impl.KeyInfoBuilder;
import org.opensaml.xmlsec.signature.impl.SignatureBuilder;
import org.opensaml.xmlsec.signature.impl.X509CertificateBuilder;
import org.opensaml.xmlsec.signature.impl.X509DataBuilder;
import org.opensaml.xmlsec.signature.support.SignatureConstants;
import org.opensaml.xmlsec.signature.support.Signer;

/**
 * LogoutResponse 构造器：生成带状态码与 InResponseTo 的登出回执 XML。
 * POST 绑定的回执在实例配置要求时做 XML 签名（与断言响应同姿态）；
 * Redirect 绑定回执是 query 签名形态，本期不产生签名（已在规格中列明为互通限制）。
 *
 * @author kewen
 * @since 2026-12-12
 */
public class SamlLogoutResponseBuilder {

    /** 部分登出状态码：会话归属不一致、仅终止当前会话时使用。 */
    private static final String PARTIAL_LOGOUT = "urn:oasis:names:tc:SAML:2.0:status:PartialLogout";

    /** IdP 签名密钥服务。 */
    private final SamlSigningKeyManager keyManager;

    public SamlLogoutResponseBuilder(SamlSigningKeyManager keyManager) {
        this.keyManager = keyManager;
    }

    /**
     * 构造 LogoutResponse XML。
     *
     * @param config        应用配置（决定回送目标与是否签名）
     * @param idpEntityId   IdP entityID（Issuer）
     * @param request       已校验的登出请求（取其 ID 回填 InResponseTo）
     * @param success       是否完全成功；归属不一致仅终止当前会话时为 false（PartialLogout）
     * @return LogoutResponse 的 XML 文本（尚未做绑定编码）
     */
    public String buildXml(SamlApplicationConfig config, String idpEntityId,
                           SamlLogoutRequest request, boolean success) {
        SamlOpenSamlBootstrap.initialize();

        // 1. 组装未签名的回执骨架：状态、Issuer、Destination、InResponseTo 一次齐备。
        LogoutResponse response = new LogoutResponseBuilder().buildObject();
        response.setID("_lr_" + UUID.randomUUID());
        response.setIssueInstant(Instant.now());
        response.setVersion(SAMLVersion.VERSION_20);
        response.setDestination(config.effectiveSloUrl());
        response.setInResponseTo(request.getRequestId());
        response.setIssuer(issuer(idpEntityId));

        Status status = new StatusBuilder().buildObject();
        StatusCode statusCode = new StatusCodeBuilder().buildObject();
        statusCode.setValue(success ? StatusCode.SUCCESS : PARTIAL_LOGOUT);
        status.setStatusCode(statusCode);
        response.setStatus(status);

        // 2. 签名只走 POST 绑定：XML 签名随报文走，Redirect 的 query 签名不在本期实现范围内。
        //    是否签名与断言响应共用 signResponse 配置，避免同一实例两套签名口径。
        if (config.isSignResponse() && request.getBinding() == SamlLogoutRequest.Binding.POST) {
            sign(response, keyManager.key());
        }

        // 3. 序列化为 XML 文本，绑定编码由调用方按请求绑定完成。
        return SamlXmlSupport.marshallToString(response);
    }

    /** 对 SAML 对象签名（与断言响应同一签名算法与密钥信息形态）。 */
    private void sign(SignableSAMLObject object, SamlSigningKeyManager.SamlIdpKey key) {
        Signature signature = new SignatureBuilder().buildObject();
        signature.setSigningCredential(new BasicCredential(
                key.certificate().getPublicKey(), key.privateKey()));
        signature.setSignatureAlgorithm(SignatureConstants.ALGO_ID_SIGNATURE_RSA_SHA256);
        signature.setCanonicalizationAlgorithm(SignatureConstants.ALGO_ID_C14N_EXCL_OMIT_COMMENTS);
        signature.setKeyInfo(keyInfo(key));
        object.setSignature(signature);
        try {
            Marshaller marshaller = XMLObjectProviderRegistrySupport.getMarshallerFactory()
                    .getMarshaller(object);
            marshaller.marshall(object);
            Signer.signObject(signature);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to sign SAML logout response", e);
        }
    }

    /** 构造只含证书的 KeyInfo。 */
    private KeyInfo keyInfo(SamlSigningKeyManager.SamlIdpKey key) {
        KeyInfo keyInfo = new KeyInfoBuilder().buildObject();
        var x509Data = new X509DataBuilder().buildObject();
        var x509Certificate = new X509CertificateBuilder().buildObject();
        x509Certificate.setValue(key.certificateBase64());
        x509Data.getX509Certificates().add(x509Certificate);
        keyInfo.getX509Datas().add(x509Data);
        return keyInfo;
    }

    /** 构造 Issuer。 */
    private Issuer issuer(String value) {
        Issuer issuer = new IssuerBuilder().buildObject();
        issuer.setValue(value);
        return issuer;
    }
}
