package com.cu.identityhub.plugin.application.saml;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 SAML 应用配置的解析、默认值与非法配置拒绝。
 *
 * @author kewen
 * @since 2026-12-07
 */
class SamlApplicationConfigParserTest {

    private final SamlApplicationConfigParser parser = new SamlApplicationConfigParser(new ObjectMapper());

    @Test
    void parsesFullConfiguration() {
        SamlApplicationConfig config = parser.parse(application("""
                {"acsUrl":"http://localhost:8080/acs",
                 "nameIdFormat":"urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress",
                 "nameIdAttribute":"email",
                 "signResponse":true,
                 "audience":"custom-audience"}
                """));

        assertThat(config.getAcsUrl()).isEqualTo("http://localhost:8080/acs");
        assertThat(config.getNameIdFormat()).isEqualTo(SamlApplicationConfig.FORMAT_EMAIL_ADDRESS);
        assertThat(config.getNameIdAttribute()).isEqualTo(SamlApplicationConfig.ATTRIBUTE_EMAIL);
        assertThat(config.isSignResponse()).isTrue();
        assertThat(config.getAudience()).isEqualTo("custom-audience");
    }

    @Test
    void appliesDefaults() {
        SamlApplicationConfig config = parser.parse(application("""
                {"acsUrl":"https://sp.example.com/saml/acs"}
                """));

        assertThat(config.getNameIdFormat()).isEqualTo(SamlApplicationConfig.FORMAT_UNSPECIFIED);
        assertThat(config.getNameIdAttribute()).isEqualTo(SamlApplicationConfig.ATTRIBUTE_USERNAME);
        assertThat(config.isSignResponse()).isFalse();
        assertThat(config.getAudience()).isNull();
        assertThat(config.effectiveAudience("sp-test")).isEqualTo("sp-test");
        assertThat(config.getSloUrl()).isNull();
        assertThat(config.effectiveSloUrl()).isEqualTo("https://sp.example.com/saml/acs");
        assertThat(config.getSpSigningCertificate()).isNull();
    }

    @Test
    void parsesSpSigningCertificatePem() {
        SamlSigningKeyManager.SamlIdpKey key = SamlTestSupport.spSigningKey();
        String pem = SamlTestSupport.spCertificatePem(key.certificate());
        // PEM 中的换行在 JSON 属性里以 \n 转义出现，解析须剥离头尾与空白后解码。
        String jsonPem = pem.replace("\n", "\\n");
        SamlApplicationConfig config = parser.parse(application("""
                {"acsUrl":"http://localhost:8080/acs",
                 "spSigningCertificate":"%s"}
                """.formatted(jsonPem)));

        assertThat(config.getSpSigningCertificate()).isNotNull();
        assertThat(config.getSpSigningCertificate().getSubjectX500Principal())
                .isEqualTo(key.certificate().getSubjectX500Principal());
        assertThat(config.getSpSigningCertificate().getPublicKey()).isEqualTo(key.certificate().getPublicKey());
    }

    @Test
    void blankSpSigningCertificateIsTreatedAsAbsent() {
        SamlApplicationConfig config = parser.parse(application("""
                {"acsUrl":"http://localhost:8080/acs",
                 "spSigningCertificate":"  "}
                """));

        assertThat(config.getSpSigningCertificate()).isNull();
    }

    @Test
    void rejectsInvalidSpSigningCertificate() {
        assertInvalid("""
                {"acsUrl":"http://localhost:8080/acs",
                 "spSigningCertificate":"-----BEGIN CERTIFICATE-----\\nnot-base64-der\\n-----END CERTIFICATE-----"}
                """);
    }

    @Test
    void parsesSloUrlWhenConfigured() {
        SamlApplicationConfig config = parser.parse(application("""
                {"acsUrl":"http://localhost:8080/acs",
                 "sloUrl":"http://localhost:8080/logout/saml2/slo"}
                """));

        assertThat(config.getSloUrl()).isEqualTo("http://localhost:8080/logout/saml2/slo");
        assertThat(config.effectiveSloUrl()).isEqualTo("http://localhost:8080/logout/saml2/slo");
    }

    @Test
    void rejectsRelativeSloUrl() {
        assertInvalid("""
                {"acsUrl":"http://localhost:8080/acs",
                 "sloUrl":"/logout/saml2/slo"}
                """);
    }

    @Test
    void rejectsMissingAcsUrl() {
        assertInvalid("""
                {"nameIdFormat":"urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified"}
                """);
    }

    @Test
    void rejectsRelativeAcsUrl() {
        assertInvalid("""
                {"acsUrl":"/login/saml2/sso/demo"}
                """);
    }

    @Test
    void rejectsUnsupportedNameIdFormat() {
        assertInvalid("""
                {"acsUrl":"http://localhost:8080/acs",
                 "nameIdFormat":"urn:oasis:names:tc:SAML:2.0:nameid-format:entity"}
                """);
    }

    @Test
    void rejectsUnsupportedNameIdAttribute() {
        assertInvalid("""
                {"acsUrl":"http://localhost:8080/acs",
                 "nameIdAttribute":"phone"}
                """);
    }

    @Test
    void rejectsNonBooleanSignResponse() {
        assertInvalid("""
                {"acsUrl":"http://localhost:8080/acs",
                 "signResponse":"yes"}
                """);
    }

    private void assertInvalid(String attributes) {
        assertThatThrownBy(() -> parser.parse(application(attributes)))
                .isInstanceOf(ApplicationPluginException.class)
                .satisfies(exception -> assertThat(((ApplicationPluginException) exception).getErrorCode())
                        .isEqualTo(ApplicationPluginErrorCode.INVALID_APPLICATION_CONFIG));
    }

    private ApplicationPluginInstanceView application(String attributes) {
        return new ApplicationPluginInstanceView("saml-app", "sp-test", "saml", "SAML App", attributes);
    }
}
