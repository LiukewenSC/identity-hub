package com.cu.identityhub.plugin.authentication.saml;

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
import org.opensaml.saml.common.SignableSAMLObject;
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
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Security;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

/**
 * 测试夹具：生成自签 IdP 证书并构造可签名的 SAMLResponse。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class SamlTestSupport {

    static {
        Security.addProvider(new BouncyCastleProvider());
        SamlOpenSamlBootstrap.initialize();
    }

    private SamlTestSupport() {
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

    public static SamlPluginConfig config(TestIdentity idp) {
        return SamlPluginConfig.fromJson("""
                {
                  "idpEntityId":"idp-test",
                  "idpSsoUrl":"http://localhost:9010/saml/sso",
                  "spEntityId":"sp-test",
                  "acsUrl":"http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback",
                  "idpCertificate":"%s"
                }
                """.formatted(idp.certificateBase64()));
    }

    public static String buildResponse(ResponseOptions options) {
        SamlOpenSamlBootstrap.initialize();
        String responseIssuer = options.responseIssuer == null ? options.idpEntityId : options.responseIssuer;
        String assertionIssuer = options.assertionIssuer == null ? options.idpEntityId : options.assertionIssuer;
        String audienceUri = options.audience == null ? options.spEntityId : options.audience;
        String recipient = options.recipient == null ? options.acsUrl : options.recipient;
        String inResponseTo = options.inResponseTo == null ? options.requestId : options.inResponseTo;
        String destination = options.destination == null ? options.acsUrl : options.destination;
        String subjectRecipient = options.subjectRecipient == null ? recipient : options.subjectRecipient;
        String subjectInResponseTo = options.subjectInResponseTo == null
                ? inResponseTo : options.subjectInResponseTo;

        Response response = new ResponseBuilder().buildObject();
        response.setID("_response_" + UUID.randomUUID());
        response.setIssueInstant(Instant.now());
        response.setVersion(SAMLVersion.VERSION_20);
        response.setInResponseTo(inResponseTo);
        response.setDestination(destination);
        response.setIssuer(issuer(responseIssuer));

        Status status = new StatusBuilder().buildObject();
        StatusCode statusCode = new StatusCodeBuilder().buildObject();
        statusCode.setValue(options.statusCode);
        status.setStatusCode(statusCode);
        response.setStatus(status);

        var assertion = new AssertionBuilder().buildObject();
        assertion.setID("_assertion_" + UUID.randomUUID());
        assertion.setIssueInstant(Instant.now());
        assertion.setVersion(SAMLVersion.VERSION_20);
        assertion.setIssuer(issuer(assertionIssuer));

        Subject subject = new SubjectBuilder().buildObject();
        if (options.includeNameId) {
            NameID nameId = new NameIDBuilder().buildObject();
            nameId.setFormat(NameIDType.UNSPECIFIED);
            nameId.setValue(options.nameId);
            subject.setNameID(nameId);
        }
        SubjectConfirmation confirmation = new SubjectConfirmationBuilder().buildObject();
        confirmation.setMethod(SubjectConfirmation.METHOD_BEARER);
        SubjectConfirmationData confirmationData = new SubjectConfirmationDataBuilder().buildObject();
        confirmationData.setRecipient(subjectRecipient);
        confirmationData.setInResponseTo(subjectInResponseTo);
        confirmationData.setNotOnOrAfter(options.subjectNotOnOrAfter);
        confirmation.setSubjectConfirmationData(confirmationData);
        subject.getSubjectConfirmations().add(confirmation);
        assertion.setSubject(subject);

        Conditions conditions = new ConditionsBuilder().buildObject();
        conditions.setNotBefore(options.notBefore);
        conditions.setNotOnOrAfter(options.notOnOrAfter);
        AudienceRestriction restriction = new AudienceRestrictionBuilder().buildObject();
        Audience audience = new AudienceBuilder().buildObject();
        audience.setURI(audienceUri);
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

        if (options.includeDisplayNameAttribute) {
            AttributeStatement statement = new AttributeStatementBuilder().buildObject();
            Attribute attribute = new AttributeBuilder().buildObject();
            attribute.setName("displayName");
            attribute.getAttributeValues().add(xsString(options.displayName));
            statement.getAttributes().add(attribute);
            assertion.getAttributeStatements().add(statement);
        }

        if (options.signAssertion) {
            signObject(assertion, options.idp);
        }
        response.getAssertions().add(assertion);
        if (options.signResponse) {
            signObject(response, options.idp);
        }
        String xml = SamlXmlSupport.marshallToString(response);
        return Base64.getEncoder().encodeToString(xml.getBytes(java.nio.charset.StandardCharsets.UTF_8));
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

    private static void signObject(SignableSAMLObject object, TestIdentity identity) {
        Signature signature = new SignatureBuilder().buildObject();
        BasicCredential credential = new BasicCredential(
                identity.keyPair().getPublic(), identity.keyPair().getPrivate());
        signature.setSigningCredential(credential);
        signature.setSignatureAlgorithm(SignatureConstants.ALGO_ID_SIGNATURE_RSA_SHA256);
        signature.setCanonicalizationAlgorithm(SignatureConstants.ALGO_ID_C14N_EXCL_OMIT_COMMENTS);
        signature.setKeyInfo(buildKeyInfo(identity.certificate()));
        object.setSignature(signature);
        try {
            Marshaller marshaller = XMLObjectProviderRegistrySupport.getMarshallerFactory().getMarshaller(object);
            marshaller.marshall(object);
            Signer.signObject(signature);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to sign SAML object", e);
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

    public static final class ResponseOptions {

        public final TestIdentity idp;
        public String idpEntityId = "idp-test";
        public String spEntityId = "sp-test";
        public String acsUrl = "http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback";
        public String destination;
        public String requestId = "_request-1";
        public String nameId = "admin";
        public String displayName = "Administrator";
        public String responseIssuer;
        public String assertionIssuer;
        public String audience;
        public String recipient;
        public String subjectRecipient;
        public String subjectInResponseTo;
        public String inResponseTo;
        public String statusCode = StatusCode.SUCCESS;
        public Instant notBefore = Instant.now().minusSeconds(60);
        public Instant notOnOrAfter = Instant.now().plusSeconds(600);
        public Instant subjectNotOnOrAfter = Instant.now().plusSeconds(600);
        public boolean includeNameId = true;
        public boolean includeDisplayNameAttribute = true;
        public boolean signAssertion = true;
        public boolean signResponse = false;

        public ResponseOptions(TestIdentity idp) {
            this.idp = idp;
        }
    }
}
