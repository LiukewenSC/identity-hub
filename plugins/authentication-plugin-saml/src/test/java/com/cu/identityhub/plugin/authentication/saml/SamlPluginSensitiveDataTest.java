package com.cu.identityhub.plugin.authentication.saml;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SamlPluginSensitiveDataTest {

    @Test
    void configErrorDoesNotEchoCertificateOrAttributes() {
        String sensitive = "SENSITIVE-CERTIFICATE-VALUE";
        String json = """
                {"idpEntityId":"idp","idpSsoUrl":"http://idp/sso","spEntityId":"sp",
                 "acsUrl":"http://sp/acs","idpCertificate":"%s"}
                """.formatted(sensitive);

        assertThatThrownBy(() -> SamlPluginConfig.fromJson(json))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(error.getMessage()).doesNotContain(sensitive));
    }

    @Test
    void invalidResponseErrorDoesNotEchoResponseMaterial() {
        String sensitive = "SENSITIVE-SAML-RESPONSE-MATERIAL";

        assertThatThrownBy(() -> new SamlResponseParser().parse(sensitive))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(error.getMessage()).doesNotContain(sensitive));
    }
}
