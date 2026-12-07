package com.cu.sso.plugin.saml;

import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.plugin.core.model.PluginErrorCode;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.opensaml.saml.saml2.core.Response;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SamlResponseParserTest {

    private static SamlTestSupport.TestIdentity idp;

    @BeforeAll
    static void setUpIdentity() throws Exception {
        idp = SamlTestSupport.identity("idp-parser-test");
    }

    @Test
    void parsesValidResponse() {
        SamlTestSupport.ResponseOptions options = new SamlTestSupport.ResponseOptions(idp);
        options.signAssertion = false;

        Response response = new SamlResponseParser().parse(SamlTestSupport.buildResponse(options));

        assertThat(response.getID()).isNotBlank();
        assertThat(response.getAssertions()).hasSize(1);
        assertThat(response.getAssertions().get(0).getSubject().getNameID().getValue()).isEqualTo("admin");
    }

    @Test
    void rejectsMalformedBase64() {
        assertPluginFailure("not-base64");
    }

    @Test
    void rejectsDoctypeAndExternalEntities() {
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE samlp:Response [ <!ENTITY xxe SYSTEM "file:///C:/Windows/win.ini"> ]>
                <samlp:Response xmlns:samlp="urn:oasis:names:tc:SAML:2.0:protocol">
                  <samlp:Status>
                    <samlp:StatusCode Value="urn:oasis:names:tc:SAML:2.0:status:Success"/>
                  </samlp:Status>
                  <samlp:Extensions>&xxe;</samlp:Extensions>
                </samlp:Response>
                """;
        String encoded = Base64.getEncoder().encodeToString(xml.getBytes(StandardCharsets.UTF_8));

        assertPluginFailure(encoded);
    }

    private void assertPluginFailure(String encoded) {
        assertThatThrownBy(() -> new SamlResponseParser().parse(encoded))
                .isInstanceOf(AuthenticationPluginException.class)
                .satisfies(error -> assertThat(((AuthenticationPluginException) error).getErrorCode())
                        .isEqualTo(PluginErrorCode.AUTHENTICATION_FAILED));
    }
}
