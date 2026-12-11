package com.cu.identityhub.plugin.authentication.saml;

import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.opensaml.saml.saml2.core.Assertion;
import org.opensaml.saml.saml2.core.StatusCode;

import java.time.Instant;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SamlResponseValidatorTest {

    private static SamlTestSupport.TestIdentity idp;
    private final SamlResponseValidator validator = new SamlResponseValidator();

    @BeforeAll
    static void setUpIdentity() throws Exception {
        idp = SamlTestSupport.identity("idp-validator-test");
    }

    @Test
    void acceptsValidProtocolFields() {
        Assertion assertion = validate(options -> {
        });

        assertThat(assertion.getSubject().getNameID().getValue()).isEqualTo("admin");
    }

    @Test
    void rejectsNonSuccessStatus() {
        assertInvalid(options -> options.statusCode = StatusCode.AUTHN_FAILED);
    }

    @Test
    void rejectsWrongResponseIssuer() {
        assertInvalid(options -> options.responseIssuer = "other-idp");
    }

    @Test
    void rejectsWrongAssertionIssuer() {
        assertInvalid(options -> options.assertionIssuer = "other-idp");
    }

    @Test
    void rejectsWrongAudience() {
        assertInvalid(options -> options.audience = "other-sp");
    }

    @Test
    void rejectsWrongDestination() {
        assertInvalid(options -> options.destination = "http://evil/acs");
    }

    @Test
    void rejectsWrongSubjectRecipient() {
        assertInvalid(options -> options.subjectRecipient = "http://evil/acs");
    }

    @Test
    void rejectsWrongSubjectInResponseTo() {
        assertInvalid(options -> options.subjectInResponseTo = "_other-request");
    }

    @Test
    void rejectsWrongResponseInResponseToAsProtocolState() {
        assertThatThrownBy(() -> validate(options -> options.inResponseTo = "_other-request"))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> {
                    assertThat(((AuthenticationException) error).getCode())
                            .isEqualTo("INVALID_PROTOCOL_STATE");
                    assertThat(((AuthenticationException) error).getCategory())
                            .isEqualTo(ErrorCategory.USAGE);
                });
    }

    @Test
    void rejectsExpiredAssertion() {
        assertInvalid(options -> options.notOnOrAfter = Instant.now().minusSeconds(120));
    }

    @Test
    void rejectsNotYetValidAssertion() {
        assertInvalid(options -> options.notBefore = Instant.now().plusSeconds(120));
    }

    @Test
    void rejectsMissingNameId() {
        assertInvalid(options -> options.includeNameId = false);
    }

    private Assertion validate(Consumer<SamlTestSupport.ResponseOptions> customizer) {
        SamlTestSupport.ResponseOptions options = new SamlTestSupport.ResponseOptions(idp);
        options.signAssertion = false;
        customizer.accept(options);
        var response = new SamlResponseParser().parse(SamlTestSupport.buildResponse(options));
        return validator.validate(response, SamlTestSupport.config(idp), options.requestId);
    }

    private void assertInvalid(Consumer<SamlTestSupport.ResponseOptions> customizer) {
        assertThatThrownBy(() -> validate(customizer))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCategory())
                        .isEqualTo(ErrorCategory.AUTHENTICATION));
    }
}
