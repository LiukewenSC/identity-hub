package com.cu.identityhub.plugin.authentication.saml;

import org.junit.jupiter.api.Test;
import org.opensaml.core.xml.config.XMLObjectProviderRegistrySupport;
import org.opensaml.core.xml.io.Unmarshaller;
import org.opensaml.saml.common.xml.SAMLConstants;
import org.opensaml.saml.saml2.core.AuthnRequest;
import org.springframework.web.util.UriComponentsBuilder;
import org.w3c.dom.Element;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.Inflater;

import static org.assertj.core.api.Assertions.assertThat;

class SamlAuthnRequestBuilderTest {

    @Test
    void buildsRedirectUrlWithExpectedAuthnRequestFields() throws Exception {
        SamlTestSupport.TestIdentity idp = SamlTestSupport.identity("idp-request-test");
        SamlPluginConfig config = SamlPluginConfig.fromJson("""
                {
                  "idpEntityId":"idp-test",
                  "idpSsoUrl":"http://localhost:9010/saml/sso",
                  "spEntityId":"identity-hub-sp",
                  "acsUrl":"http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback",
                  "idpCertificate":"%s",
                  "nameIdFormat":"urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress"
                }
                """.formatted(idp.certificateBase64()));
        SamlAuthContext context = new SamlAuthContext();
        context.setTraceId("trace-1");
        context.setState("relay-state-1");
        context.setRequestId("_request-1");

        String url = new SamlAuthnRequestBuilder().build(config, context);

        assertThat(url).startsWith("http://localhost:9010/saml/sso?");
        assertThat(queryValue(url, "RelayState")).isEqualTo("relay-state-1");
        String samlRequest = queryValue(url, "SAMLRequest");
        assertThat(samlRequest).isNotBlank();

        AuthnRequest request = parse(samlRequest);
        assertThat(request.getID()).isEqualTo("_request-1");
        assertThat(request.getDestination()).isEqualTo("http://localhost:9010/saml/sso");
        assertThat(request.getAssertionConsumerServiceURL())
                .isEqualTo("http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback");
        assertThat(request.getProtocolBinding()).isEqualTo(SAMLConstants.SAML2_POST_BINDING_URI);
        assertThat(request.getIssuer().getValue()).isEqualTo("identity-hub-sp");
        assertThat(request.getNameIDPolicy().getFormat())
                .isEqualTo("urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress");
        assertThat(request.getNameIDPolicy().getAllowCreate()).isTrue();
    }

    @Test
    void repeatedBuildsWorkWithSharedOpenSamlInitialization() throws Exception {
        SamlTestSupport.TestIdentity idp = SamlTestSupport.identity("idp-request-repeat-test");
        SamlPluginConfig config = SamlPluginConfig.fromJson("""
                {
                  "idpEntityId":"idp-test",
                  "idpSsoUrl":"http://localhost:9010/saml/sso",
                  "spEntityId":"sp-test",
                  "acsUrl":"http://localhost:9001/acs",
                  "idpCertificate":"%s"
                }
                """.formatted(idp.certificateBase64()));

        for (int i = 0; i < 2; i++) {
            SamlAuthContext context = new SamlAuthContext();
            context.setTraceId("trace-" + i);
            context.setState("relay-" + i);
            context.setRequestId("_request-" + i);
            String url = new SamlAuthnRequestBuilder().build(config, context);
            assertThat(parse(queryValue(url, "SAMLRequest")).getID()).isEqualTo("_request-" + i);
        }
    }

    private String queryValue(String url, String name) {
        String value = UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst(name);
        return value == null ? null : org.springframework.web.util.UriUtils.decode(value, StandardCharsets.UTF_8);
    }

    private AuthnRequest parse(String encodedRequest) throws Exception {
        byte[] compressed = Base64.getDecoder().decode(encodedRequest);
        Inflater inflater = new Inflater(true);
        inflater.setInput(compressed);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        while (!inflater.finished()) {
            int count = inflater.inflate(buffer);
            if (count == 0 && inflater.needsInput()) {
                break;
            }
            output.write(buffer, 0, count);
        }
        inflater.end();
        String xml = output.toString(StandardCharsets.UTF_8);
        Element element = SamlXmlSupport.parseSafely(xml).getDocumentElement();
        Unmarshaller unmarshaller = XMLObjectProviderRegistrySupport.getUnmarshallerFactory()
                .getUnmarshaller(element);
        return (AuthnRequest) unmarshaller.unmarshall(element);
    }
}
