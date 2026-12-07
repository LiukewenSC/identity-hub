package com.cu.sso.plugin.saml;

import com.cu.sso.plugin.core.model.AuthenticationPluginException;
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
                .isInstanceOf(AuthenticationPluginException.class)
                .satisfies(error -> assertThat(error.getMessage()).doesNotContain(sensitive));
    }

    @Test
    void invalidResponseErrorDoesNotEchoResponseMaterial() {
        String sensitive = "SENSITIVE-SAML-RESPONSE-MATERIAL";

        assertThatThrownBy(() -> new SamlResponseParser().parse(sensitive))
                .isInstanceOf(AuthenticationPluginException.class)
                .satisfies(error -> assertThat(error.getMessage()).doesNotContain(sensitive));
    }
}
