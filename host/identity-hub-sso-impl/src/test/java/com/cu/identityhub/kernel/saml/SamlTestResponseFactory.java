package com.cu.identityhub.kernel.saml;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.opensaml.core.xml.XMLObjectBuilderFactory;
import org.opensaml.core.xml.config.XMLObjectProviderRegistrySupport;
import org.opensaml.core.xml.io.Marshaller;
import org.opensaml.core.xml.schema.XSString;
import org.opensaml.saml.common.SAMLVersion;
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
import org.opensaml.saml.saml2.core.NameIDType;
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

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Security;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

/**
 * identity-hub-sso-impl 集成测试夹具：生成自签 IdP 证书并构造真实签名的 SAMLResponse。
 */
public final class SamlTestResponseFactory {

    static {
        Security.addProvider(new BouncyCastleProvider());
        com.cu.identityhub.plugin.authentication.saml.SamlOpenSamlBootstrap.initialize();
    }

    private SamlTestResponseFactory() {
    }

    public static TestIdentity identity(String cn) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair keyPair = generator.generateKeyPair();

        X500Name name = new X500Name("CN=" + cn + ", O=Test, C=CN");
        Date from = new Date(System.currentTimeMillis() - 60_000);
        Date to = new Date(System.currentTimeMillis() + 24L * 3600 * 1000);
        X509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                name, BigInteger.valueOf(System.currentTimeMillis()), from, to, name, keyPair.getPublic());
        ContentSigner signer = new JcaContentSignerBuilder("SHA256withRSA").build(keyPair.getPrivate());
        X509Certificate certificate = new JcaX509CertificateConverter().getCertificate(builder.build(signer));
        return new TestIdentity(keyPair, certificate);
    }

    public static String signedResponse(TestIdentity idp, String requestId, String idpEntityId,
                                        String spEntityId, String acsUrl, String nameId,
                                        String displayName) {
        Response response = new ResponseBuilder().buildObject();
        response.setID("_response_" + UUID.randomUUID());
        response.setIssueInstant(Instant.now());
        response.setVersion(SAMLVersion.VERSION_20);
        response.setInResponseTo(requestId);
        response.setDestination(acsUrl);
        response.setIssuer(issuer(idpEntityId));

        Status status = new StatusBuilder().buildObject();
        StatusCode statusCode = new StatusCodeBuilder().buildObject();
        statusCode.setValue(StatusCode.SUCCESS);
        status.setStatusCode(statusCode);
        response.setStatus(status);

        var assertion = new AssertionBuilder().buildObject();
        assertion.setID("_assertion_" + UUID.randomUUID());
        assertion.setIssueInstant(Instant.now());
        assertion.setVersion(SAMLVersion.VERSION_20);
        assertion.setIssuer(issuer(idpEntityId));

        Subject subject = new SubjectBuilder().buildObject();
        NameID nameID = new NameIDBuilder().buildObject();
        nameID.setFormat(NameIDType.UNSPECIFIED);
        nameID.setValue(nameId);
        subject.setNameID(nameID);
        SubjectConfirmation confirmation = new SubjectConfirmationBuilder().buildObject();
        confirmation.setMethod(SubjectConfirmation.METHOD_BEARER);
        SubjectConfirmationData confirmationData = new SubjectConfirmationDataBuilder().buildObject();
        confirmationData.setRecipient(acsUrl);
        confirmationData.setInResponseTo(requestId);
        confirmationData.setNotOnOrAfter(Instant.now().plus(Duration.ofMinutes(10)));
        confirmation.setSubjectConfirmationData(confirmationData);
        subject.getSubjectConfirmations().add(confirmation);
        assertion.setSubject(subject);

        Conditions conditions = new ConditionsBuilder().buildObject();
        conditions.setNotBefore(Instant.now().minusSeconds(60));
        conditions.setNotOnOrAfter(Instant.now().plus(Duration.ofMinutes(10)));
        AudienceRestriction restriction = new AudienceRestrictionBuilder().buildObject();
        Audience audience = new AudienceBuilder().buildObject();
        audience.setURI(spEntityId);
        restriction.getAudiences().add(audience);
        conditions.getAudienceRestrictions().add(restriction);
        assertion.setConditions(conditions);

        AuthnStatement authnStatement = new AuthnStatementBuilder().buildObject();
        authnStatement.setAuthnInstant(Instant.now());
        authnStatement.setSessionIndex(assertion.getID());
        AuthnContext authnContext = new AuthnContextBuilder().buildObject();
        AuthnContextClassRef classRef = new AuthnContextClassRefBuilder().buildObject();
        classRef.setURI(AuthnContext.PPT_AUTHN_CTX);
        authnContext.setAuthnContextClassRef(classRef);
        authnStatement.setAuthnContext(authnContext);
        assertion.getAuthnStatements().add(authnStatement);

        AttributeStatement attributeStatement = new AttributeStatementBuilder().buildObject();
        Attribute attribute = new AttributeBuilder().buildObject();
        attribute.setName("displayName");
        attribute.getAttributeValues().add(xsString(displayName));
        attributeStatement.getAttributes().add(attribute);
        assertion.getAttributeStatements().add(attributeStatement);

        signAssertion(assertion, idp);
        response.getAssertions().add(assertion);

        try {
            String xml = com.cu.identityhub.plugin.authentication.saml.SamlXmlSupport.marshallToString(response);
            return Base64.getEncoder().encodeToString(xml.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("Unable to marshal SAML response", e);
        }
    }

    private static Issuer issuer(String value) {
        Issuer issuer = new IssuerBuilder().buildObject();
        issuer.setValue(value);
        return issuer;
    }

    private static XSString xsString(String value) {
        XMLObjectBuilderFactory builderFactory = XMLObjectProviderRegistrySupport.getBuilderFactory();
        var builder = builderFactory.getBuilder(XSString.TYPE_NAME);
        XSString xsString = (XSString) builder.buildObject(AttributeValue.DEFAULT_ELEMENT_NAME, XSString.TYPE_NAME);
        xsString.setValue(value);
        return xsString;
    }

    private static void signAssertion(org.opensaml.saml.saml2.core.Assertion assertion, TestIdentity identity) {
        try {
            Signature signature = new SignatureBuilder().buildObject();
            BasicCredential credential = new BasicCredential(
                    identity.keyPair().getPublic(), identity.keyPair().getPrivate());
            signature.setSigningCredential(credential);
            signature.setSignatureAlgorithm(SignatureConstants.ALGO_ID_SIGNATURE_RSA_SHA256);
            signature.setCanonicalizationAlgorithm(SignatureConstants.ALGO_ID_C14N_EXCL_OMIT_COMMENTS);
            signature.setKeyInfo(buildKeyInfo(identity.certificate()));
            assertion.setSignature(signature);

            Marshaller marshaller = XMLObjectProviderRegistrySupport.getMarshallerFactory().getMarshaller(assertion);
            marshaller.marshall(assertion);
            Signer.signObject(signature);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to sign SAML assertion", e);
        }
    }

    private static KeyInfo buildKeyInfo(X509Certificate certificate) {
        try {
            KeyInfo keyInfo = new KeyInfoBuilder().buildObject();
            var x509Data = new X509DataBuilder().buildObject();
            var x509Certificate = new X509CertificateBuilder().buildObject();
            x509Certificate.setValue(Base64.getEncoder().encodeToString(certificate.getEncoded()));
            x509Data.getX509Certificates().add(x509Certificate);
            keyInfo.getX509Datas().add(x509Data);
            return keyInfo;
        } catch (Exception e) {
            throw new IllegalStateException("Unable to build KeyInfo", e);
        }
    }

    public record TestIdentity(KeyPair keyPair, X509Certificate certificate) {

        public String certificateBase64() {
            try {
                return Base64.getEncoder().encodeToString(certificate.getEncoded());
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
