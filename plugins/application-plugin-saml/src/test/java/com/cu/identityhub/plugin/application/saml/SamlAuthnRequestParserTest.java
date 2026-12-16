package com.cu.identityhub.plugin.application.saml;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.opensaml.saml.common.xml.SAMLConstants;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 Redirect AuthnRequest 的解码、解析与协议校验。
 *
 * @author kewen
 * @since 2026-12-07
 */
class SamlAuthnRequestParserTest {

    private static final String ACS = "http://localhost:8080/acs";
    private static final String DESTINATION = "http://localhost:9001/application/saml/authorize";

    private final SamlAuthnRequestParser parser = new SamlAuthnRequestParser();
    private final ApplicationPluginInstanceView application =
            SamlTestSupport.application("sp-test", ACS, SamlApplicationConfig.FORMAT_UNSPECIFIED);
    private final SamlApplicationConfig config = SamlTestSupport.config(ACS);

    @Test
    void parsesValidRedirectRequest() {
        SamlTestSupport.RequestSpec spec = new SamlTestSupport.RequestSpec();
        spec.destination = DESTINATION;
        spec.acsUrl = ACS;
        String samlRequest = SamlTestSupport.encodedAuthnRequest(spec);

        SamlAuthnRequest request = parser.parse(
                application, config, parameters(samlRequest, "state-1"), DESTINATION);

        assertThat(request.getRequestId()).isEqualTo("_request-1");
        assertThat(request.getIssuer()).isEqualTo("sp-test");
        assertThat(request.getAcsUrl()).isEqualTo(ACS);
        assertThat(request.getRelayState()).isEqualTo("state-1");
        assertThat(request.isIdpInitiated()).isFalse();
        assertThat(request.isSignatureVerified()).isFalse();
    }

    @Test
    void parsesIdpInitiatedRequest() {
        SamlAuthnRequest request = parser.parse(
                application, config, parameters(null, null), DESTINATION);

        assertThat(request.isIdpInitiated()).isTrue();
        assertThat(request.getRequestId()).isNull();
        assertThat(request.getAcsUrl()).isEqualTo(ACS);
    }

    @Test
    void resolvesIssuerFromRequestAndSpParameter() {
        SamlTestSupport.RequestSpec spec = new SamlTestSupport.RequestSpec();
        Map<String, String> requestParameters = parameters(SamlTestSupport.encodedAuthnRequest(spec), null);
        Map<String, String> spParameters = parameters(null, null);

        assertThat(parser.resolveIssuer(requestParameters)).isEqualTo("sp-test");
        assertThat(parser.resolveIssuer(spParameters)).isEqualTo("sp-test");
    }

    @Test
    void rejectsMissingRequestAndSp() {
        assertError(() -> parser.resolveIssuer(Map.of()), ApplicationPluginErrorCode.INVALID_AUTHORIZATION_REQUEST);
    }

    @Test
    void rejectsSignedRequest() {
        SamlTestSupport.RequestSpec spec = new SamlTestSupport.RequestSpec();
        String samlRequest = SamlTestSupport.encodedAuthnRequest(spec);
        Map<String, String> parameters = parameters(samlRequest, null);
        parameters.put("Signature", "signed");

        assertError(() -> parser.parse(application, config, parameters, DESTINATION),
                ApplicationPluginErrorCode.UNSUPPORTED_RESPONSE_TYPE);
    }

    @Test
    void redirectSignedWithConfiguredCertificateIsVerified() {
        SamlSigningKeyManager.SamlIdpKey spKey = SamlTestSupport.spSigningKey();
        SamlApplicationConfig certConfig = SamlTestSupport.config(ACS, spKey.certificate());
        SamlTestSupport.RequestSpec spec = new SamlTestSupport.RequestSpec();
        spec.destination = DESTINATION;
        spec.acsUrl = ACS;
        Map<String, String> signed = SamlTestSupport.signedRedirectParameters(
                parameters(SamlTestSupport.encodedAuthnRequest(spec), "state-1"), spKey.privateKey());

        SamlAuthnRequest request = parser.parse(application, certConfig, signed, DESTINATION);

        assertThat(request.isSignatureVerified()).isTrue();
        assertThat(request.getRequestId()).isEqualTo("_request-1");
    }

    @Test
    void redirectTamperedSignatureWithConfiguredCertificateIsRejected() {
        SamlSigningKeyManager.SamlIdpKey spKey = SamlTestSupport.spSigningKey();
        SamlApplicationConfig certConfig = SamlTestSupport.config(ACS, spKey.certificate());
        SamlTestSupport.RequestSpec spec = new SamlTestSupport.RequestSpec();
        spec.destination = DESTINATION;
        spec.acsUrl = ACS;
        Map<String, String> signed = SamlTestSupport.signedRedirectParameters(
                parameters(SamlTestSupport.encodedAuthnRequest(spec), "state-1"), spKey.privateKey());
        String signature = signed.get("Signature");
        signed.put("Signature", (signature.charAt(0) == 'A' ? 'B' : 'A') + signature.substring(1));

        assertError(() -> parser.parse(application, certConfig, signed, DESTINATION),
                ApplicationPluginErrorCode.INVALID_AUTHORIZATION_REQUEST);
    }

    @Test
    void redirectUnsupportedSigAlgWithConfiguredCertificateIsRejected() {
        SamlSigningKeyManager.SamlIdpKey spKey = SamlTestSupport.spSigningKey();
        SamlApplicationConfig certConfig = SamlTestSupport.config(ACS, spKey.certificate());
        SamlTestSupport.RequestSpec spec = new SamlTestSupport.RequestSpec();
        spec.destination = DESTINATION;
        spec.acsUrl = ACS;
        Map<String, String> signed = SamlTestSupport.signedRedirectParameters(
                parameters(SamlTestSupport.encodedAuthnRequest(spec), null), spKey.privateKey());
        signed.put("SigAlg", "http://example.com/unsupported-alg");

        assertError(() -> parser.parse(application, certConfig, signed, DESTINATION),
                ApplicationPluginErrorCode.INVALID_AUTHORIZATION_REQUEST);
    }

    @Test
    void xmlSignedWithConfiguredCertificateIsVerified() {
        SamlSigningKeyManager.SamlIdpKey spKey = SamlTestSupport.spSigningKey();
        SamlApplicationConfig certConfig = SamlTestSupport.config(ACS, spKey.certificate());
        SamlTestSupport.RequestSpec spec = new SamlTestSupport.RequestSpec();
        spec.destination = DESTINATION;
        spec.acsUrl = ACS;

        SamlAuthnRequest request = parser.parse(application, certConfig,
                parameters(SamlTestSupport.encodedSignedAuthnRequest(spec, spKey), null), DESTINATION);

        assertThat(request.isSignatureVerified()).isTrue();
    }

    @Test
    void xmlSignedWithoutCertificateIsRejected() {
        SamlSigningKeyManager.SamlIdpKey spKey = SamlTestSupport.spSigningKey();
        SamlTestSupport.RequestSpec spec = new SamlTestSupport.RequestSpec();
        spec.destination = DESTINATION;
        spec.acsUrl = ACS;

        assertError(() -> parser.parse(application, config,
                parameters(SamlTestSupport.encodedSignedAuthnRequest(spec, spKey), null), DESTINATION),
                ApplicationPluginErrorCode.UNSUPPORTED_RESPONSE_TYPE);
    }

    @Test
    void rejectsAcsMismatch() {
        SamlTestSupport.RequestSpec spec = new SamlTestSupport.RequestSpec();
        spec.acsUrl = "http://evil.example.com/acs";

        assertError(() -> parser.parse(application, config,
                parameters(SamlTestSupport.encodedAuthnRequest(spec), null), DESTINATION),
                ApplicationPluginErrorCode.INVALID_REDIRECT_URI);
    }

    @Test
    void rejectsDestinationMismatch() {
        SamlTestSupport.RequestSpec spec = new SamlTestSupport.RequestSpec();
        spec.destination = "http://evil.example.com/sso";

        assertError(() -> parser.parse(application, config,
                parameters(SamlTestSupport.encodedAuthnRequest(spec), null), DESTINATION),
                ApplicationPluginErrorCode.INVALID_PROTOCOL_STATE);
    }

    @Test
    void rejectsExpiredIssueInstant() {
        SamlTestSupport.RequestSpec spec = new SamlTestSupport.RequestSpec();
        spec.issueInstant = Instant.now().minus(10, ChronoUnit.MINUTES);

        assertError(() -> parser.parse(application, config,
                parameters(SamlTestSupport.encodedAuthnRequest(spec), null), DESTINATION),
                ApplicationPluginErrorCode.INVALID_PROTOCOL_STATE);
    }

    @Test
    void rejectsMissingRequestId() {
        SamlTestSupport.RequestSpec spec = new SamlTestSupport.RequestSpec();
        spec.id = "";

        assertError(() -> parser.parse(application, config,
                parameters(SamlTestSupport.encodedAuthnRequest(spec), null), DESTINATION),
                ApplicationPluginErrorCode.INVALID_PROTOCOL_STATE);
    }

    @Test
    void rejectsIssuerMismatch() {
        SamlTestSupport.RequestSpec spec = new SamlTestSupport.RequestSpec();
        spec.issuer = "other-sp";

        assertError(() -> parser.parse(application, config,
                parameters(SamlTestSupport.encodedAuthnRequest(spec), null), DESTINATION),
                ApplicationPluginErrorCode.INVALID_AUTHORIZATION_REQUEST);
    }

    @Test
    void rejectsForceAuthn() {
        SamlTestSupport.RequestSpec spec = new SamlTestSupport.RequestSpec();
        spec.forceAuthn = Boolean.TRUE;

        assertError(() -> parser.parse(application, config,
                parameters(SamlTestSupport.encodedAuthnRequest(spec), null), DESTINATION),
                ApplicationPluginErrorCode.UNSUPPORTED_RESPONSE_TYPE);
    }

    @Test
    void rejectsPassiveRequest() {
        SamlTestSupport.RequestSpec spec = new SamlTestSupport.RequestSpec();
        spec.isPassive = Boolean.TRUE;

        assertError(() -> parser.parse(application, config,
                parameters(SamlTestSupport.encodedAuthnRequest(spec), null), DESTINATION),
                ApplicationPluginErrorCode.UNSUPPORTED_RESPONSE_TYPE);
    }

    @Test
    void rejectsNonPostProtocolBinding() {
        SamlTestSupport.RequestSpec spec = new SamlTestSupport.RequestSpec();
        spec.protocolBinding = SAMLConstants.SAML2_REDIRECT_BINDING_URI;

        assertError(() -> parser.parse(application, config,
                parameters(SamlTestSupport.encodedAuthnRequest(spec), null), DESTINATION),
                ApplicationPluginErrorCode.UNSUPPORTED_RESPONSE_TYPE);
    }

    @Test
    void rejectsUnsupportedNameIdFormat() {
        SamlTestSupport.RequestSpec spec = new SamlTestSupport.RequestSpec();
        spec.nameIdFormat = "urn:oasis:names:tc:SAML:2.0:nameid-format:entity";

        assertError(() -> parser.parse(application, config,
                parameters(SamlTestSupport.encodedAuthnRequest(spec), null), DESTINATION),
                ApplicationPluginErrorCode.UNSUPPORTED_RESPONSE_TYPE);
    }

    @Test
    void rejectsOverlongRelayState() {
        assertError(() -> parser.parse(application, config,
                parameters(SamlTestSupport.encodedAuthnRequest(new SamlTestSupport.RequestSpec()),
                        "x".repeat(81)), DESTINATION),
                ApplicationPluginErrorCode.INVALID_AUTHORIZATION_REQUEST);
    }

    @Test
    void rejectsInvalidEncoding() {
        assertError(() -> parser.parse(application, config,
                parameters("not-a-valid-saml-request", null), DESTINATION),
                ApplicationPluginErrorCode.INVALID_AUTHORIZATION_REQUEST);
    }

    private Map<String, String> parameters(String samlRequest, String relayState) {
        Map<String, String> parameters = new LinkedHashMap<>();
        if (samlRequest != null) {
            parameters.put("SAMLRequest", samlRequest);
        } else {
            parameters.put("sp", "sp-test");
        }
        if (relayState != null) {
            parameters.put("RelayState", relayState);
        }
        return parameters;
    }

    private void assertError(org.assertj.core.api.ThrowableAssert.ThrowingCallable callable,
                             ApplicationPluginErrorCode errorCode) {
        assertThatThrownBy(callable)
                .isInstanceOf(ApplicationPluginException.class)
                .satisfies(exception -> assertThat(((ApplicationPluginException) exception).getErrorCode())
                        .isEqualTo(errorCode));
    }
}
