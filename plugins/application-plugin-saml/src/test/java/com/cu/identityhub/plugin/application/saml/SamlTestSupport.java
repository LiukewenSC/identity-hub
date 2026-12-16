package com.cu.identityhub.plugin.application.saml;

import com.cu.identityhub.plugin.application.core.host.ApplicationPluginStateService;
import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.host.ApplicationUserDirectory;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationUserView;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.opensaml.core.xml.config.XMLObjectProviderRegistrySupport;
import org.opensaml.core.xml.io.Marshaller;
import org.opensaml.core.xml.io.Unmarshaller;
import org.opensaml.core.xml.io.UnmarshallerFactory;
import org.opensaml.saml.common.SAMLVersion;
import org.opensaml.saml.common.SignableSAMLObject;
import org.opensaml.saml.common.xml.SAMLConstants;
import org.opensaml.saml.saml2.core.AuthnRequest;
import org.opensaml.saml.saml2.core.Issuer;
import org.opensaml.saml.saml2.core.LogoutRequest;
import org.opensaml.saml.saml2.core.LogoutResponse;
import org.opensaml.saml.saml2.core.NameID;
import org.opensaml.saml.saml2.core.NameIDPolicy;
import org.opensaml.saml.saml2.core.Response;
import org.opensaml.saml.saml2.core.SessionIndex;
import org.opensaml.saml.saml2.core.impl.AuthnRequestBuilder;
import org.opensaml.saml.saml2.core.impl.IssuerBuilder;
import org.opensaml.saml.saml2.core.impl.LogoutRequestBuilder;
import org.opensaml.saml.saml2.core.impl.NameIDBuilder;
import org.opensaml.saml.saml2.core.impl.NameIDPolicyBuilder;
import org.opensaml.saml.saml2.core.impl.SessionIndexBuilder;
import org.opensaml.saml.security.impl.SAMLSignatureProfileValidator;
import org.opensaml.security.credential.BasicCredential;
import org.opensaml.security.x509.BasicX509Credential;
import org.opensaml.xmlsec.signature.Signature;
import org.opensaml.xmlsec.signature.impl.KeyInfoBuilder;
import org.opensaml.xmlsec.signature.impl.SignatureBuilder;
import org.opensaml.xmlsec.signature.impl.X509CertificateBuilder;
import org.opensaml.xmlsec.signature.impl.X509DataBuilder;
import org.opensaml.xmlsec.signature.support.SignatureConstants;
import org.opensaml.xmlsec.signature.support.SignatureValidator;
import org.opensaml.xmlsec.signature.support.Signer;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.w3c.dom.Element;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * SAML 应用插件测试夹具：构造 AuthnRequest、应用视图、MySQL 数据源并解析响应。
 *
 * @author kewen
 * @since 2026-12-07
 */
final class SamlTestSupport {

    /** Redirect 绑定测试签名算法 URI。 */
    static final String REDIRECT_SIG_ALG = "http://www.w3.org/2001/04/xmldsig-more#rsa-sha256";

    private SamlTestSupport() {
    }

    static ApplicationPluginStateService stateService() {
        return new InMemoryApplicationPluginStateService();
    }

    static ApplicationPluginInstanceView application(String key, String acsUrl, String nameIdFormat) {
        String attributes = """
                {"acsUrl":"%s","nameIdFormat":"%s","nameIdAttribute":"username"}
                """.formatted(acsUrl, nameIdFormat);
        return new ApplicationPluginInstanceView("saml-app", key, "saml", "SAML App", attributes);
    }

    /** 带 SP 签名证书的应用视图：attributes 经 Jackson 写出以便 PEM 正确转义。 */
    static ApplicationPluginInstanceView application(String key, String acsUrl, String nameIdFormat,
                                                     X509Certificate spCertificate) {
        try {
            ObjectMapper mapper = new ObjectMapper();
            ObjectNode node = mapper.createObjectNode();
            node.put("acsUrl", acsUrl);
            node.put("nameIdFormat", nameIdFormat);
            node.put("nameIdAttribute", SamlApplicationConfig.ATTRIBUTE_USERNAME);
            if (spCertificate != null) {
                node.put("spSigningCertificate", spCertificatePem(spCertificate));
            }
            return new ApplicationPluginInstanceView(
                    "saml-app", key, "saml", "SAML App", mapper.writeValueAsString(node));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static SamlApplicationConfig config(String acsUrl) {
        return new SamlApplicationConfig(
                acsUrl,
                SamlApplicationConfig.FORMAT_UNSPECIFIED,
                SamlApplicationConfig.ATTRIBUTE_USERNAME,
                false,
                null,
                null,
                null);
    }

    static SamlApplicationConfig config(String acsUrl, X509Certificate spCertificate) {
        return new SamlApplicationConfig(
                acsUrl,
                SamlApplicationConfig.FORMAT_UNSPECIFIED,
                SamlApplicationConfig.ATTRIBUTE_USERNAME,
                false,
                null,
                null,
                spCertificate);
    }

    /** 生成一对测试用 SP 签名密钥（复用 IdP 密钥管理器的自签生成路径）。 */
    static SamlSigningKeyManager.SamlIdpKey spSigningKey() {
        return new SamlSigningKeyManager(stateService(), new ObjectMapper()).key();
    }

    static String spCertificatePem(X509Certificate certificate) {
        try {
            String base64 = Base64.getMimeEncoder(64, new byte[]{'\n'})
                    .encodeToString(certificate.getEncoded());
            return "-----BEGIN CERTIFICATE-----\n" + base64 + "\n-----END CERTIFICATE-----";
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** 按 Redirect 绑定规范顺序构造签名原文并回填 SigAlg/Signature 参数。 */
    static Map<String, String> signedRedirectParameters(Map<String, String> base, PrivateKey privateKey) {
        try {
            Map<String, String> parameters = new LinkedHashMap<>(base);
            StringBuilder content = new StringBuilder();
            content.append("SAMLRequest=")
                    .append(URLEncoder.encode(parameters.get("SAMLRequest"), StandardCharsets.UTF_8));
            if (parameters.containsKey("RelayState") && parameters.get("RelayState") != null) {
                content.append("&RelayState=")
                        .append(URLEncoder.encode(parameters.get("RelayState"), StandardCharsets.UTF_8));
            }
            content.append("&SigAlg=").append(URLEncoder.encode(REDIRECT_SIG_ALG, StandardCharsets.UTF_8));
            java.security.Signature signer = java.security.Signature.getInstance("SHA256withRSA");
            signer.initSign(privateKey);
            signer.update(content.toString().getBytes(StandardCharsets.UTF_8));
            parameters.put("SigAlg", REDIRECT_SIG_ALG);
            parameters.put("Signature", Base64.getEncoder().encodeToString(signer.sign()));
            return parameters;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** 对 OpenSAML 对象做 XML 签名（与响应构造器同一算法与 KeyInfo 形态）。 */
    static void signXml(SignableSAMLObject object, SamlSigningKeyManager.SamlIdpKey key) {
        try {
            SamlOpenSamlBootstrap.initialize();
            Signature signature = new SignatureBuilder().buildObject();
            signature.setSigningCredential(new BasicCredential(
                    key.certificate().getPublicKey(), key.privateKey()));
            signature.setSignatureAlgorithm(SignatureConstants.ALGO_ID_SIGNATURE_RSA_SHA256);
            signature.setCanonicalizationAlgorithm(SignatureConstants.ALGO_ID_C14N_EXCL_OMIT_COMMENTS);
            var keyInfo = new KeyInfoBuilder().buildObject();
            var x509Data = new X509DataBuilder().buildObject();
            var x509Certificate = new X509CertificateBuilder().buildObject();
            x509Certificate.setValue(certificateBase64(key));
            x509Data.getX509Certificates().add(x509Certificate);
            keyInfo.getX509Datas().add(x509Data);
            signature.setKeyInfo(keyInfo);
            object.setSignature(signature);
            Marshaller marshaller = XMLObjectProviderRegistrySupport.getMarshallerFactory()
                    .getMarshaller(object);
            marshaller.marshall(object);
            Signer.signObject(signature);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static ApplicationUserView user() {
        return new ApplicationUserView(
                1L,
                "E0001",
                "admin",
                "Administrator",
                "admin@example.com",
                "13800000000",
                "D001",
                List.of("D001"));
    }

    static ApplicationRegistry registry(ApplicationPluginInstanceView application) {
        return new ApplicationRegistry() {
            @Override
            public Optional<ApplicationPluginInstanceView> findByApplicationPluginInstanceId(String id) {
                return application.applicationPluginInstanceId().equals(id)
                        ? Optional.of(application) : Optional.empty();
            }

            @Override
            public Optional<ApplicationPluginInstanceView> findByApplicationPluginIdAndKey(
                    String pluginId, String key) {
                return application.applicationPluginId().equals(pluginId)
                        && application.applicationPluginInstanceKey().equals(key)
                        ? Optional.of(application) : Optional.empty();
            }
        };
    }

    static ApplicationUserDirectory userDirectory() {
        return uuid -> Optional.of(user());
    }

    static String encodedAuthnRequest(RequestSpec spec) {
        // Builder 与 Marshaller 都依赖 OpenSAML 全局配置：夹具助手自行初始化，避免测试顺序依赖。
        SamlOpenSamlBootstrap.initialize();
        return SamlXmlSupport.deflateAndBase64Encode(SamlXmlSupport.marshallToString(buildAuthnRequest(spec)));
    }

    /** 构造带 XML 签名的 AuthnRequest（Redirect 解码承载，供 XML 签名分支测试）。 */
    static String encodedSignedAuthnRequest(RequestSpec spec, SamlSigningKeyManager.SamlIdpKey key) {
        SamlOpenSamlBootstrap.initialize();
        AuthnRequest request = buildAuthnRequest(spec);
        signXml(request, key);
        return SamlXmlSupport.deflateAndBase64Encode(SamlXmlSupport.marshallToString(request));
    }

    private static AuthnRequest buildAuthnRequest(RequestSpec spec) {
        SamlOpenSamlBootstrap.initialize();
        AuthnRequest request = new AuthnRequestBuilder().buildObject();
        request.setID(spec.id);
        request.setIssueInstant(spec.issueInstant);
        request.setVersion(spec.version);
        request.setDestination(spec.destination);
        request.setAssertionConsumerServiceURL(spec.acsUrl);
        request.setProtocolBinding(spec.protocolBinding);
        request.setForceAuthn(spec.forceAuthn);
        request.setIsPassive(spec.isPassive);

        Issuer requestIssuer = new IssuerBuilder().buildObject();
        requestIssuer.setValue(spec.issuer);
        request.setIssuer(requestIssuer);

        if (spec.nameIdFormat != null) {
            NameIDPolicy policy = new NameIDPolicyBuilder().buildObject();
            policy.setFormat(spec.nameIdFormat);
            policy.setAllowCreate(true);
            request.setNameIDPolicy(policy);
        }
        return request;
    }

    static String encodedLogoutRequest(LogoutRequestSpec spec) {
        SamlOpenSamlBootstrap.initialize();
        String xml = SamlXmlSupport.marshallToString(buildLogoutRequest(spec));
        return spec.redirectBinding
                ? SamlXmlSupport.deflateAndBase64Encode(xml)
                : Base64.getEncoder().encodeToString(xml.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /** 构造带 XML 签名的 LogoutRequest，按 spec 绑定编码。 */
    static String encodedSignedLogoutRequest(LogoutRequestSpec spec, SamlSigningKeyManager.SamlIdpKey key) {
        SamlOpenSamlBootstrap.initialize();
        LogoutRequest request = buildLogoutRequest(spec);
        signXml(request, key);
        String xml = SamlXmlSupport.marshallToString(request);
        return spec.redirectBinding
                ? SamlXmlSupport.deflateAndBase64Encode(xml)
                : Base64.getEncoder().encodeToString(xml.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static LogoutRequest buildLogoutRequest(LogoutRequestSpec spec) {
        SamlOpenSamlBootstrap.initialize();
        LogoutRequest request = new LogoutRequestBuilder().buildObject();
        request.setID(spec.id);
        request.setIssueInstant(spec.issueInstant);
        request.setVersion(SAMLVersion.VERSION_20);
        request.setDestination(spec.destination);
        request.setNotOnOrAfter(spec.notOnOrAfter);
        Issuer requestIssuer = new IssuerBuilder().buildObject();
        requestIssuer.setValue(spec.issuer);
        request.setIssuer(requestIssuer);
        if (spec.nameId != null) {
            NameID nameId = new NameIDBuilder().buildObject();
            nameId.setValue(spec.nameId);
            nameId.setFormat(spec.nameIdFormat);
            request.setNameID(nameId);
        }
        if (spec.sessionIndex != null) {
            SessionIndex sessionIndex = new SessionIndexBuilder().buildObject();
            sessionIndex.setValue(spec.sessionIndex);
            request.getSessionIndexes().add(sessionIndex);
        }
        return request;
    }

    static LogoutResponse parseLogoutResponse(String encoded, boolean redirectBinding) {
        SamlOpenSamlBootstrap.initialize();
        String xml = redirectBinding
                ? SamlXmlSupport.inflateAndBase64Decode(encoded)
                : SamlXmlSupport.base64Decode(encoded);
        Element element = SamlXmlSupport.parseSafely(xml).getDocumentElement();
        UnmarshallerFactory factory = XMLObjectProviderRegistrySupport.getUnmarshallerFactory();
        Unmarshaller unmarshaller = factory.getUnmarshaller(element);
        try {
            return (LogoutResponse) unmarshaller.unmarshall(element);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static Response parseResponse(String samlResponse) {
        SamlOpenSamlBootstrap.initialize();
        String xml = SamlXmlSupport.base64Decode(samlResponse);
        Element element = SamlXmlSupport.parseSafely(xml).getDocumentElement();
        UnmarshallerFactory factory = XMLObjectProviderRegistrySupport.getUnmarshallerFactory();
        Unmarshaller unmarshaller = factory.getUnmarshaller(element);
        try {
            return (Response) unmarshaller.unmarshall(element);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static void verifySignature(Signature signature, SamlSigningKeyManager.SamlIdpKey key) throws Exception {
        new SAMLSignatureProfileValidator().validate(signature);
        SignatureValidator.validate(signature, new BasicX509Credential(key.certificate()));
    }

    static void setRequestContext(String baseUrl) {
        URI uri = URI.create(baseUrl);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setScheme(uri.getScheme());
        request.setServerName(uri.getHost());
        request.setServerPort(uri.getPort() < 0 ? 80 : uri.getPort());
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    static void clearRequestContext() {
        RequestContextHolder.resetRequestAttributes();
    }

    static String certificateBase64(SamlSigningKeyManager.SamlIdpKey key) {
        try {
            return Base64.getEncoder().encodeToString(key.certificate().getEncoded());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * AuthnRequest 构造参数。
     *
     * @author kewen
     * @since 2026-12-07
     */
    static final class RequestSpec {

        String id = "_request-1";
        String issuer = "sp-test";
        String destination = "http://localhost:9001/application/saml/authorize";
        String acsUrl = "http://localhost:8080/acs";
        String protocolBinding = SAMLConstants.SAML2_POST_BINDING_URI;
        String nameIdFormat;
        Instant issueInstant = Instant.now();
        SAMLVersion version = SAMLVersion.VERSION_20;
        Boolean forceAuthn = Boolean.FALSE;
        Boolean isPassive = Boolean.FALSE;
    }

    /**
     * LogoutRequest 构造参数。
     *
     * @author kewen
     * @since 2026-12-12
     */
    static final class LogoutRequestSpec {

        String id = "_logout-1";
        String issuer = "sp-test";
        String destination = "http://localhost:9001/application/saml/logout";
        String nameId = "admin";
        String nameIdFormat;
        String sessionIndex = "SS_1";
        Instant notOnOrAfter;
        Instant issueInstant = Instant.now();
        boolean redirectBinding = true;
    }
}
