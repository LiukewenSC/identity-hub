package com.cu.identityhub.plugin.application.saml;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.core.model.ApplicationUserView;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.opensaml.saml.saml2.core.Assertion;
import org.opensaml.saml.saml2.core.Attribute;
import org.opensaml.saml.saml2.core.Response;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 SAMLResponse 的字段、NameID 映射、属性与签名。
 *
 * @author kewen
 * @since 2026-12-07
 */
class SamlResponseBuilderTest {

    private static final String IDP_ENTITY_ID = "http://localhost:9001/application/saml/metadata";
    private static final String ACS = "http://localhost:8080/acs";

    @TempDir
    Path tempDir;

    private SamlSigningKeyManager keyManager;
    private SamlResponseBuilder builder;

    @BeforeEach
    void setUp() {
        keyManager = new SamlSigningKeyManager(SamlTestSupport.stateService(), new ObjectMapper());
        builder = new SamlResponseBuilder(keyManager);
    }

    @Test
    void buildsSignedSpInitiatedResponse() throws Exception {
        Response response = response(SamlTestSupport.config(ACS), null, "_request-1");

        assertThat(response.getDestination()).isEqualTo(ACS);
        assertThat(response.getInResponseTo()).isEqualTo("_request-1");
        assertThat(response.getIssuer().getValue()).isEqualTo(IDP_ENTITY_ID);
        assertThat(response.getStatus().getStatusCode().getValue()).isEqualTo("urn:oasis:names:tc:SAML:2.0:status:Success");

        Assertion assertion = response.getAssertions().get(0);
        assertThat(assertion.getIssuer().getValue()).isEqualTo(IDP_ENTITY_ID);
        assertThat(assertion.getSubject().getNameID().getValue()).isEqualTo("admin");
        assertThat(assertion.getSubject().getNameID().getFormat())
                .isEqualTo(SamlApplicationConfig.FORMAT_UNSPECIFIED);
        assertThat(assertion.getSubject().getSubjectConfirmations().get(0)
                .getSubjectConfirmationData().getRecipient()).isEqualTo(ACS);
        assertThat(assertion.getSubject().getSubjectConfirmations().get(0)
                .getSubjectConfirmationData().getInResponseTo()).isEqualTo("_request-1");
        assertThat(assertion.getConditions().getNotBefore()).isNotNull();
        assertThat(assertion.getConditions().getNotOnOrAfter()).isNotNull();
        assertThat(assertion.getConditions().getAudienceRestrictions().get(0)
                .getAudiences().get(0).getURI()).isEqualTo("sp-test");
        assertThat(assertion.getAuthnStatements().get(0).getSessionIndex()).isEqualTo("session-1");
        assertThat(assertion.getAuthnStatements().get(0).getAuthnContext()
                .getAuthnContextClassRef().getURI()).isEqualTo("urn:oasis:names:tc:SAML:2.0:ac:classes:unspecified");

        SamlTestSupport.verifySignature(assertion.getSignature(), keyManager.key());
    }

    @Test
    void buildsUnsolicitedResponseWithoutInResponseTo() throws Exception {
        Response response = response(SamlTestSupport.config(ACS), null, null);

        assertThat(response.getInResponseTo()).isNull();
        assertThat(response.getAssertions().get(0).getSubject().getSubjectConfirmations().get(0)
                .getSubjectConfirmationData().getInResponseTo()).isNull();
        SamlTestSupport.verifySignature(response.getAssertions().get(0).getSignature(), keyManager.key());
    }

    @Test
    void signsResponseWhenConfigured() throws Exception {
        SamlApplicationConfig config = new SamlApplicationConfig(
                ACS,
                SamlApplicationConfig.FORMAT_UNSPECIFIED,
                SamlApplicationConfig.ATTRIBUTE_USERNAME,
                true,
                null,
                null,
                null);

        Response response = response(config, null, "_request-1");

        assertThat(response.getSignature()).isNotNull();
        SamlTestSupport.verifySignature(response.getSignature(), keyManager.key());
        assertThat(response.getAssertions().get(0).getSignature()).isNotNull();
    }

    @Test
    void mapsAllNameIdFormats() {
        assertThat(nameId(SamlApplicationConfig.FORMAT_UNSPECIFIED, null)).isEqualTo("admin");
        assertThat(nameId(SamlApplicationConfig.FORMAT_EMAIL_ADDRESS, null)).isEqualTo("admin@example.com");
        assertThat(nameId(SamlApplicationConfig.FORMAT_PERSISTENT, null)).isEqualTo("E0001");

        String first = nameId(SamlApplicationConfig.FORMAT_TRANSIENT, null);
        String second = nameId(SamlApplicationConfig.FORMAT_TRANSIENT, null);
        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void requestedNameIdFormatOverridesConfigDefault() {
        assertThat(nameId(SamlApplicationConfig.FORMAT_UNSPECIFIED,
                SamlApplicationConfig.FORMAT_EMAIL_ADDRESS)).isEqualTo("admin@example.com");
    }

    @Test
    void includesStandardAttributesAndSkipsEmptyValues() {
        Response response = response(SamlTestSupport.config(ACS), null, "_request-1");
        Map<String, Attribute> attributes = response.getAssertions().get(0).getAttributeStatements().get(0)
                .getAttributes().stream()
                .collect(Collectors.toMap(Attribute::getName, Function.identity()));

        assertThat(attributes.get("urn:oid:0.9.2342.19200300.100.1.1").getFriendlyName())
                .isEqualTo("uid");
        assertThat(attributes.get("urn:oid:2.16.840.1.113730.3.1.241").getFriendlyName())
                .isEqualTo("displayName");
        assertThat(attributes.get("urn:oid:0.9.2342.19200300.100.1.3").getFriendlyName())
                .isEqualTo("mail");
        assertThat(attributes.get("urn:oid:2.5.4.20").getFriendlyName())
                .isEqualTo("telephoneNumber");
        assertThat(attributes.get("urn:identity-hub:employeeNo").getFriendlyName())
                .isEqualTo("employeeNo");
        assertThat(attributes.get("urn:identity-hub:deptCode").getFriendlyName())
                .isEqualTo("deptCode");
        assertThat(attributes.get("urn:identity-hub:deptCodes").getFriendlyName())
                .isEqualTo("deptCodes");
    }

    @Test
    void rejectsEmailNameIdWhenEmailIsMissing() {
        ApplicationUserView user = new ApplicationUserView(
                1L, "E0001", "admin", "Administrator", null, null, null, List.of());

        assertThatThrownBy(() -> builder.build(
                SamlTestSupport.config(ACS),
                "sp-test",
                user,
                IDP_ENTITY_ID,
                ACS,
                "_request-1",
                SamlApplicationConfig.FORMAT_EMAIL_ADDRESS,
                "session-1"))
                .isInstanceOf(ApplicationPluginException.class)
                .satisfies(exception -> assertThat(((ApplicationPluginException) exception).getErrorCode())
                        .isEqualTo(ApplicationPluginErrorCode.INVALID_PROTOCOL_STATE));
    }

    @Test
    void usesConfiguredAudienceOverride() {
        SamlApplicationConfig config = new SamlApplicationConfig(
                ACS,
                SamlApplicationConfig.FORMAT_UNSPECIFIED,
                SamlApplicationConfig.ATTRIBUTE_USERNAME,
                false,
                "custom-audience",
                null,
                null);

        Response response = response(config, null, "_request-1");

        assertThat(response.getAssertions().get(0).getConditions().getAudienceRestrictions().get(0)
                .getAudiences().get(0).getURI()).isEqualTo("custom-audience");
    }

    @Test
    void rotationKeepsOldAssertionVerifiableAndSignsNewWithActive() throws Exception {
        SamlSigningKeyManager.SamlIdpKey oldKey = keyManager.key();
        Response oldResponse = response(SamlTestSupport.config(ACS), null, "_request-old");
        String nextKeyId = keyManager.rotate().keyId();
        keyManager.activate(nextKeyId);
        SamlSigningKeyManager.SamlIdpKey newKey = keyManager.key();

        Response newResponse = response(SamlTestSupport.config(ACS), null, "_request-new");

        SamlTestSupport.verifySignature(newResponse.getAssertions().get(0).getSignature(), newKey);
        SamlTestSupport.verifySignature(oldResponse.getAssertions().get(0).getSignature(), oldKey);
        assertThat(keyManager.publishedIdpKeys()).hasSize(2);
        assertThat(keyManager.key().certificateBase64()).isEqualTo(newKey.certificateBase64());
    }

    private Response response(SamlApplicationConfig config, String requestedFormat, String requestId) {
        String samlResponse = builder.build(
                config,
                "sp-test",
                SamlTestSupport.user(),
                IDP_ENTITY_ID,
                ACS,
                requestId,
                requestedFormat,
                "session-1");
        return SamlTestSupport.parseResponse(samlResponse);
    }

    private String nameId(String format, String requestedFormat) {
        Response response = response(new SamlApplicationConfig(
                ACS, format, SamlApplicationConfig.ATTRIBUTE_USERNAME, false, null, null, null),
                requestedFormat, "_request-1");
        return response.getAssertions().get(0).getSubject().getNameID().getValue();
    }
}
