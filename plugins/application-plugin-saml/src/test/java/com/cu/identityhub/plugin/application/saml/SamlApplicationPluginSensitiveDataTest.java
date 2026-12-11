package com.cu.identityhub.plugin.application.saml;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证错误消息不回显 SAMLRequest、RelayState 或应用配置内容。
 *
 * @author kewen
 * @since 2026-12-07
 */
class SamlApplicationPluginSensitiveDataTest {

    @Test
    void invalidAuthnRequestMessageDoesNotEchoRequest() {
        String samlRequest = "sensitive-saml-request-material";
        SamlAuthnRequestParser parser = new SamlAuthnRequestParser();

        assertThatThrownBy(() -> parser.parse(
                SamlTestSupport.application("sp-test", "http://localhost:8080/acs",
                        SamlApplicationConfig.FORMAT_UNSPECIFIED),
                SamlTestSupport.config("http://localhost:8080/acs"),
                Map.of("SAMLRequest", samlRequest, "RelayState", "sensitive-relay-state"),
                null))
                .isInstanceOf(ApplicationPluginException.class)
                .satisfies(exception -> {
                    assertThat(exception.getMessage()).doesNotContain(samlRequest);
                    assertThat(exception.getMessage()).doesNotContain("sensitive-relay-state");
                });
    }

    @Test
    void invalidApplicationConfigMessageDoesNotEchoAttributes() {
        SamlApplicationConfigParser parser = new SamlApplicationConfigParser(new ObjectMapper());
        ApplicationPluginInstanceView application = new ApplicationPluginInstanceView(
                "saml-app",
                "sp-test",
                "saml",
                "SAML App",
                "{\"acsUrl\":\"/relative\",\"clientSecret\":\"super-secret-value\"}");

        assertThatThrownBy(() -> parser.parse(application))
                .isInstanceOf(ApplicationPluginException.class)
                .satisfies(exception -> assertThat(exception.getMessage())
                        .doesNotContain("super-secret-value")
                        .doesNotContain("/relative"));
    }
}
