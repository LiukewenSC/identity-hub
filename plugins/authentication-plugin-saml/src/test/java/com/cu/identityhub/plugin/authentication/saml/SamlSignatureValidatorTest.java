package com.cu.identityhub.plugin.authentication.saml;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.opensaml.saml.saml2.core.Response;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SamlSignatureValidatorTest {

    private static SamlTestSupport.TestIdentity idp;
    private static SamlTestSupport.TestIdentity otherIdp;

    @BeforeAll
    static void setUpIdentities() throws Exception {
        idp = SamlTestSupport.identity("idp-signature-test");
        otherIdp = SamlTestSupport.identity("idp-signature-other");
    }

    @Test
    void acceptsValidAssertionSignature() {
        Response response = parse(signedResponse(true, false));

        new SamlSignatureValidator().validate(response, SamlTestSupport.config(idp));
    }

    @Test
    void acceptsValidResponseSignatureWithoutAssertionSignature() {
        Response response = parse(signedResponse(false, true));

        new SamlSignatureValidator().validate(response, SamlTestSupport.config(idp));
    }

    @Test
    void rejectsUnsignedResponse() {
        Response response = parse(signedResponse(false, false));

        assertThatThrownBy(() -> new SamlSignatureValidator().validate(response, SamlTestSupport.config(idp)))
                .isInstanceOf(AuthenticationException.class);
    }

    @Test
    void rejectsTamperedAssertion() {
        String encoded = signedResponse(true, false);
        String xml = new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
        String tamperedXml = xml.replace(">admin<", ">evil<");
        assertThat(tamperedXml).isNotEqualTo(xml);
        String tampered = Base64.getEncoder().encodeToString(tamperedXml.getBytes(StandardCharsets.UTF_8));

        Response response = parse(tampered);
        assertThatThrownBy(() -> new SamlSignatureValidator().validate(response, SamlTestSupport.config(idp)))
                .isInstanceOf(AuthenticationException.class);
    }

    @Test
    void rejectsSignatureFromAnotherCertificate() {
        Response response = parse(signedResponse(true, false));

        assertThatThrownBy(() -> new SamlSignatureValidator().validate(response, SamlTestSupport.config(otherIdp)))
                .isInstanceOf(AuthenticationException.class);
    }

    private String signedResponse(boolean signAssertion, boolean signResponse) {
        SamlTestSupport.ResponseOptions options = new SamlTestSupport.ResponseOptions(idp);
        options.signAssertion = signAssertion;
        options.signResponse = signResponse;
        return SamlTestSupport.buildResponse(options);
    }

    private Response parse(String encoded) {
        return new SamlResponseParser().parse(encoded);
    }
}
