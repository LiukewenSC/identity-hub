package com.cu.identityhub.plugin.application.saml;

import com.cu.identityhub.plugin.application.core.host.ApplicationPluginStateService;
import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.host.ApplicationUserDirectory;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationUserView;
import java.net.URI;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import org.opensaml.core.xml.config.XMLObjectProviderRegistrySupport;
import org.opensaml.core.xml.io.Unmarshaller;
import org.opensaml.core.xml.io.UnmarshallerFactory;
import org.opensaml.saml.common.SAMLVersion;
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
import org.opensaml.security.x509.BasicX509Credential;
import org.opensaml.xmlsec.signature.Signature;
import org.opensaml.xmlsec.signature.support.SignatureValidator;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.w3c.dom.Element;

/**
 * SAML 应用插件测试夹具：构造 AuthnRequest、应用视图、MySQL 数据源并解析响应。
 *
 * @author kewen
 * @since 2026-12-07
 */
final class SamlTestSupport {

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

    static SamlApplicationConfig config(String acsUrl) {
        return new SamlApplicationConfig(
                acsUrl,
                SamlApplicationConfig.FORMAT_UNSPECIFIED,
                SamlApplicationConfig.ATTRIBUTE_USERNAME,
                false,
                null,
                null);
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
        return SamlXmlSupport.deflateAndBase64Encode(SamlXmlSupport.marshallToString(request));
    }

    static String encodedLogoutRequest(LogoutRequestSpec spec) {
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
        String xml = SamlXmlSupport.marshallToString(request);
        return spec.redirectBinding
                ? SamlXmlSupport.deflateAndBase64Encode(xml)
                : Base64.getEncoder().encodeToString(xml.getBytes(java.nio.charset.StandardCharsets.UTF_8));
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
