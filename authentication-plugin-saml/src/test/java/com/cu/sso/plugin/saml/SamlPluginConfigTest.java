package com.cu.sso.plugin.saml;

import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.plugin.core.model.PluginErrorCode;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SamlPluginConfigTest {

    private static SamlTestSupport.TestIdentity idp;

    @BeforeAll
    static void setUpIdentity() throws Exception {
        idp = SamlTestSupport.identity("idp-config-test");
    }

    @Test
    void parsesRequiredFieldsAndDefaults() {
        SamlPluginConfig config = SamlPluginConfig.fromJson(json(idp.certificateBase64(), null, null));

        assertThat(config.getIdpEntityId()).isEqualTo("idp-test");
        assertThat(config.getIdpSsoUrl()).isEqualTo("http://localhost:9010/saml/sso");
        assertThat(config.getSpEntityId()).isEqualTo("sp-test");
        assertThat(config.getAcsUrl()).isEqualTo("http://localhost:9001/acs");
        assertThat(config.getNameIdFormat()).isEqualTo(SamlPluginConfig.DEFAULT_NAME_ID_FORMAT);
        assertThat(config.getDisplayNameAttribute()).isEqualTo(SamlPluginConfig.DEFAULT_DISPLAY_NAME_ATTRIBUTE);
        assertThat(config.getIdpCertificate()).isEqualTo(idp.certificate());
    }

    @Test
    void acceptsPemCertificateAndCustomOptionalFields() {
        String pem = "-----BEGIN CERTIFICATE-----"
                + idp.certificateBase64()
                + "-----END CERTIFICATE-----";

        SamlPluginConfig config = SamlPluginConfig.fromJson(json(pem,
                "urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress", "cn"));

        assertThat(config.getNameIdFormat()).isEqualTo("urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress");
        assertThat(config.getDisplayNameAttribute()).isEqualTo("cn");
        assertThat(config.getIdpCertificate()).isEqualTo(idp.certificate());
    }

    @Test
    void rejectsMissingRequiredField() {
        String json = """
                {"idpEntityId":"idp-test","idpSsoUrl":"http://localhost:9010/saml/sso",
                 "acsUrl":"http://localhost:9001/acs","idpCertificate":"%s"}
                """.formatted(idp.certificateBase64());

        assertConfigError(json);
    }

    @Test
    void rejectsInvalidJson() {
        assertConfigError("{not-json");
    }

    @Test
    void rejectsInvalidCertificate() {
        assertConfigError(json("not-a-certificate", null, null));
    }

    @Test
    void blankOptionalFieldsFallBackToDefaults() {
        SamlPluginConfig config = SamlPluginConfig.fromJson(json(idp.certificateBase64(), " ", ""));

        assertThat(config.getNameIdFormat()).isEqualTo(SamlPluginConfig.DEFAULT_NAME_ID_FORMAT);
        assertThat(config.getDisplayNameAttribute()).isEqualTo(SamlPluginConfig.DEFAULT_DISPLAY_NAME_ATTRIBUTE);
    }

    private void assertConfigError(String json) {
        assertThatThrownBy(() -> SamlPluginConfig.fromJson(json))
                .isInstanceOf(AuthenticationPluginException.class)
                .satisfies(error -> assertThat(((AuthenticationPluginException) error).getErrorCode())
                        .isEqualTo(PluginErrorCode.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG));
    }

    private String json(String certificate, String nameIdFormat, String displayNameAttribute) {
        String optionalNameId = nameIdFormat == null ? "" : """
                ,"nameIdFormat":"%s"
                """.formatted(nameIdFormat);
        String optionalDisplayName = displayNameAttribute == null ? "" : """
                ,"displayNameAttribute":"%s"
                """.formatted(displayNameAttribute);
        return """
                {
                  "idpEntityId":"idp-test",
                  "idpSsoUrl":"http://localhost:9010/saml/sso",
                  "spEntityId":"sp-test",
                  "acsUrl":"http://localhost:9001/acs",
                  "idpCertificate":"%s"%s%s
                }
                """.formatted(certificate, optionalNameId, optionalDisplayName);
    }
}
