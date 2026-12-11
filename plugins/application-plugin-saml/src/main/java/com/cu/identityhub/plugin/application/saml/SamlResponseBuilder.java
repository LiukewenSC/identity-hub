package com.cu.identityhub.plugin.application.saml;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.core.model.ApplicationUserView;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.opensaml.core.xml.XMLObjectBuilderFactory;
import org.opensaml.core.xml.config.XMLObjectProviderRegistrySupport;
import org.opensaml.core.xml.io.Marshaller;
import org.opensaml.core.xml.schema.XSString;
import org.opensaml.saml.common.SAMLVersion;
import org.opensaml.saml.common.SignableSAMLObject;
import org.opensaml.saml.saml2.core.Assertion;
import org.opensaml.saml.saml2.core.Attribute;
import org.opensaml.saml.saml2.core.AttributeStatement;
import org.opensaml.saml.saml2.core.AttributeValue;
import org.opensaml.saml.saml2.core.Audience;
import org.opensaml.saml.saml2.core.AudienceRestriction;
import org.opensaml.saml.saml2.core.AuthnContext;
import org.opensaml.saml.saml2.core.AuthnContextClassRef;
import org.opensaml.saml.saml2.core.AuthnStatement;
import org.opensaml.saml.saml2.core.Conditions;
import org.opensaml.saml.saml2.core.Issuer;
import org.opensaml.saml.saml2.core.NameID;
import org.opensaml.saml.saml2.core.Response;
import org.opensaml.saml.saml2.core.Status;
import org.opensaml.saml.saml2.core.StatusCode;
import org.opensaml.saml.saml2.core.Subject;
import org.opensaml.saml.saml2.core.SubjectConfirmation;
import org.opensaml.saml.saml2.core.SubjectConfirmationData;
import org.opensaml.saml.saml2.core.impl.AssertionBuilder;
import org.opensaml.saml.saml2.core.impl.AttributeBuilder;
import org.opensaml.saml.saml2.core.impl.AttributeStatementBuilder;
import org.opensaml.saml.saml2.core.impl.AudienceBuilder;
import org.opensaml.saml.saml2.core.impl.AudienceRestrictionBuilder;
import org.opensaml.saml.saml2.core.impl.AuthnContextBuilder;
import org.opensaml.saml.saml2.core.impl.AuthnContextClassRefBuilder;
import org.opensaml.saml.saml2.core.impl.AuthnStatementBuilder;
import org.opensaml.saml.saml2.core.impl.ConditionsBuilder;
import org.opensaml.saml.saml2.core.impl.IssuerBuilder;
import org.opensaml.saml.saml2.core.impl.NameIDBuilder;
import org.opensaml.saml.saml2.core.impl.ResponseBuilder;
import org.opensaml.saml.saml2.core.impl.StatusBuilder;
import org.opensaml.saml.saml2.core.impl.StatusCodeBuilder;
import org.opensaml.saml.saml2.core.impl.SubjectBuilder;
import org.opensaml.saml.saml2.core.impl.SubjectConfirmationBuilder;
import org.opensaml.saml.saml2.core.impl.SubjectConfirmationDataBuilder;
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
 * SAMLResponse 构造器：按应用配置生成成功响应，签名 Assertion，并在需要时签名 Response。
 *
 * <p>所有时间窗口都使用短有效期，减少 IdP 发起响应被重放的机会。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SamlResponseBuilder {

    /** 断言有效期（秒）。 */
    private static final long ASSERTION_TTL_SECONDS = 300;

    /** 允许的时钟偏差（秒）。 */
    private static final long CLOCK_SKEW_SECONDS = 60;

    /** IdP 签名密钥服务。 */
    private final SamlSigningKeyManager keyManager;

    public SamlResponseBuilder(SamlSigningKeyManager keyManager) {
        this.keyManager = keyManager;
    }

    /**
     * 构造并签名 SAMLResponse。
     *
     * @param config 应用配置
     * @param applicationKey 应用实例 key（SP entityID）
     * @param user 登录用户视图
     * @param idpEntityId IdP entityID
     * @param acsUrl SP ACS 地址
     * @param requestId AuthnRequest ID；IdP 发起时为 null
     * @param requestedNameIdFormat SP 请求的 NameID 格式；可能为空
     * @param sessionIndex 宿主登录会话标识；可能为空
     * @return Base64 编码的 SAMLResponse
     * @throws ApplicationPluginException 用户属性不足以生成 NameID 时抛出
     */
    public String build(SamlApplicationConfig config,
                        String applicationKey,
                        ApplicationUserView user,
                        String idpEntityId,
                        String acsUrl,
                        String requestId,
                        String requestedNameIdFormat,
                        String sessionIndex) {
        SamlOpenSamlBootstrap.initialize();
        SamlSigningKeyManager.SamlIdpKey key = keyManager.key();
        Instant now = Instant.now();

        Response response = new ResponseBuilder().buildObject();
        response.setID("_r_" + UUID.randomUUID());
        response.setIssueInstant(now);
        response.setVersion(SAMLVersion.VERSION_20);
        response.setDestination(acsUrl);
        if (hasText(requestId)) {
            response.setInResponseTo(requestId);
        }
        response.setIssuer(issuer(idpEntityId));

        Status status = new StatusBuilder().buildObject();
        StatusCode statusCode = new StatusCodeBuilder().buildObject();
        statusCode.setValue(StatusCode.SUCCESS);
        status.setStatusCode(statusCode);
        response.setStatus(status);

        Assertion assertion = new AssertionBuilder().buildObject();
        assertion.setID("_a_" + UUID.randomUUID());
        assertion.setIssueInstant(now);
        assertion.setVersion(SAMLVersion.VERSION_20);
        assertion.setIssuer(issuer(idpEntityId));

        String nameIdFormat = hasText(requestedNameIdFormat)
                ? requestedNameIdFormat : config.getNameIdFormat();
        assertion.setSubject(subject(user, config, nameIdFormat, acsUrl, requestId, now));
        assertion.setConditions(conditions(config, applicationKey, now));

        AuthnStatement authnStatement = new AuthnStatementBuilder().buildObject();
        authnStatement.setAuthnInstant(now);
        authnStatement.setSessionIndex(hasText(sessionIndex) ? sessionIndex : assertion.getID());
        AuthnContext authnContext = new AuthnContextBuilder().buildObject();
        AuthnContextClassRef classRef = new AuthnContextClassRefBuilder().buildObject();
        classRef.setURI(AuthnContext.UNSPECIFIED_AUTHN_CTX);
        authnContext.setAuthnContextClassRef(classRef);
        authnStatement.setAuthnContext(authnContext);
        assertion.getAuthnStatements().add(authnStatement);

        AttributeStatement attributeStatement = attributes(user);
        if (!attributeStatement.getAttributes().isEmpty()) {
            assertion.getAttributeStatements().add(attributeStatement);
        }

        // 先签 Assertion，再放入 Response；如果配置要求，再对 Response 签一次。
        sign(assertion, key);
        response.getAssertions().add(assertion);
        if (config.isSignResponse()) {
            sign(response, key);
        }

        String xml = SamlXmlSupport.marshallToString(response);
        return Base64.getEncoder().encodeToString(xml.getBytes(StandardCharsets.UTF_8));
    }

    /** 构造 Subject。 */
    private Subject subject(ApplicationUserView user,
                            SamlApplicationConfig config,
                            String nameIdFormat,
                            String acsUrl,
                            String requestId,
                            Instant now) {
        Subject subject = new SubjectBuilder().buildObject();
        NameID nameId = new NameIDBuilder().buildObject();
        nameId.setFormat(nameIdFormat);
        nameId.setValue(nameId(user, config, nameIdFormat));
        subject.setNameID(nameId);

        SubjectConfirmation confirmation = new SubjectConfirmationBuilder().buildObject();
        confirmation.setMethod(SubjectConfirmation.METHOD_BEARER);
        SubjectConfirmationData data = new SubjectConfirmationDataBuilder().buildObject();
        data.setRecipient(acsUrl);
        data.setNotOnOrAfter(now.plusSeconds(ASSERTION_TTL_SECONDS));
        if (hasText(requestId)) {
            data.setInResponseTo(requestId);
        }
        confirmation.setSubjectConfirmationData(data);
        subject.getSubjectConfirmations().add(confirmation);
        return subject;
    }

    /** 构造 Conditions 与 AudienceRestriction。 */
    private Conditions conditions(SamlApplicationConfig config, String applicationKey, Instant now) {
        Conditions conditions = new ConditionsBuilder().buildObject();
        conditions.setNotBefore(now.minusSeconds(CLOCK_SKEW_SECONDS));
        conditions.setNotOnOrAfter(now.plusSeconds(ASSERTION_TTL_SECONDS));

        AudienceRestriction restriction = new AudienceRestrictionBuilder().buildObject();
        Audience audience = new AudienceBuilder().buildObject();
        audience.setURI(config.effectiveAudience(applicationKey));
        restriction.getAudiences().add(audience);
        conditions.getAudienceRestrictions().add(restriction);
        return conditions;
    }

    /** 按 NameID 格式解析用户标识。 */
    private String nameId(ApplicationUserView user, SamlApplicationConfig config, String format) {
        String value = switch (format) {
            case SamlApplicationConfig.FORMAT_EMAIL_ADDRESS -> user.email();
            case SamlApplicationConfig.FORMAT_PERSISTENT -> user.employeeNo();
            case SamlApplicationConfig.FORMAT_TRANSIENT -> UUID.randomUUID().toString();
            default -> switch (config.getNameIdAttribute()) {
                case SamlApplicationConfig.ATTRIBUTE_EMAIL -> user.email();
                case SamlApplicationConfig.ATTRIBUTE_EMPLOYEE_NO -> user.employeeNo();
                case SamlApplicationConfig.ATTRIBUTE_DISPLAY_NAME -> user.displayName();
                default -> user.username();
            };
        };
        if (!hasText(value)) {
            throw new ApplicationPluginException(
                    ApplicationPluginErrorCode.INVALID_PROTOCOL_STATE,
                    "invalid_request",
                    "SAML user attribute is unavailable");
        }
        return value;
    }

    /** 构造标准 OID 用户属性。 */
    private AttributeStatement attributes(ApplicationUserView user) {
        AttributeStatement statement = new AttributeStatementBuilder().buildObject();
        addAttribute(statement, "urn:oid:0.9.2342.19200300.100.1.1", "uid", user.username());
        addAttribute(statement, "urn:oid:2.16.840.1.113730.3.1.241", "displayName", user.displayName());
        addAttribute(statement, "urn:oid:0.9.2342.19200300.100.1.3", "mail", user.email());
        addAttribute(statement, "urn:oid:2.5.4.20", "telephoneNumber", user.phone());
        addAttribute(statement, "urn:identity-hub:employeeNo", "employeeNo", user.employeeNo());
        addAttribute(statement, "urn:identity-hub:deptCode", "deptCode", user.primaryDeptCode());
        addAttribute(statement, "urn:identity-hub:deptCodes", "deptCodes", user.deptCodes());
        return statement;
    }

    /** 追加一个非空单值属性。 */
    private void addAttribute(AttributeStatement statement, String name, String friendlyName, String value) {
        if (!hasText(value)) {
            return;
        }
        addAttributeValues(statement, name, friendlyName, List.of(value));
    }

    /** 追加一个多值属性；空列表不产生属性。 */
    private void addAttribute(AttributeStatement statement, String name, String friendlyName, List<String> values) {
        if (values == null || values.isEmpty()) {
            return;
        }
        addAttributeValues(statement, name, friendlyName, values);
    }

    private void addAttributeValues(AttributeStatement statement, String name, String friendlyName,
                                    List<String> values) {
        Attribute attribute = new AttributeBuilder().buildObject();
        attribute.setName(name);
        attribute.setFriendlyName(friendlyName);
        attribute.setNameFormat(Attribute.URI_REFERENCE);

        XMLObjectBuilderFactory builderFactory = XMLObjectProviderRegistrySupport.getBuilderFactory();
        for (String value : values) {
            if (!hasText(value)) {
                continue;
            }
            XSString attributeValue = (XSString) builderFactory.getBuilder(XSString.TYPE_NAME)
                    .buildObject(AttributeValue.DEFAULT_ELEMENT_NAME, XSString.TYPE_NAME);
            attributeValue.setValue(value);
            attribute.getAttributeValues().add(attributeValue);
        }
        if (!attribute.getAttributeValues().isEmpty()) {
            statement.getAttributes().add(attribute);
        }
    }

    /** 对 SAML 对象签名。 */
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
            throw new IllegalStateException("Unable to sign SAML response", e);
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

    /** 判断字符串是否有内容。 */
    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
