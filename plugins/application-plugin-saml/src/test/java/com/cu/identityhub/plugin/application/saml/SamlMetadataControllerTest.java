package com.cu.identityhub.plugin.application.saml;

import java.nio.file.Path;
import java.util.Base64;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证 IdP metadata 的端点、entityID、签名证书与发布 SLO。
 *
 * @author kewen
 * @since 2026-12-07
 */
class SamlMetadataControllerTest {

    @TempDir
    Path tempDir;

    private SamlSigningKeyManager keyManager;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        keyManager = new SamlSigningKeyManager(SamlTestSupport.stateService(), new ObjectMapper());
        mockMvc = MockMvcBuilders
                .standaloneSetup(new SamlMetadataController(keyManager))
                .build();
    }

    @AfterEach
    void tearDown() {
        SamlTestSupport.clearRequestContext();
    }

    @Test
    void publishesExpectedMetadata() throws Exception {
        mockMvc.perform(get("/application/saml/metadata")
                        .with(request -> {
                            request.setScheme("http");
                            request.setServerName("localhost");
                            request.setServerPort(9001);
                            return request;
                        }))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_XML))
                .andExpect(content().string(containsString(
                        "entityID=\"http://localhost:9001/application/saml/metadata\"")))
                .andExpect(content().string(containsString("WantAuthnRequestsSigned=\"false\"")))
                .andExpect(content().string(containsString("IDPSSODescriptor")))
                .andExpect(content().string(containsString(
                        "Location=\"http://localhost:9001/application/saml/authorize\"")))
                .andExpect(content().string(containsString(
                        "urn:oasis:names:tc:SAML:2.0:bindings:HTTP-Redirect")))
                .andExpect(content().string(containsString(keyManager.certificateBase64())))
                .andExpect(content().string(containsString(SamlApplicationConfig.FORMAT_UNSPECIFIED)))
                .andExpect(content().string(containsString(SamlApplicationConfig.FORMAT_EMAIL_ADDRESS)))
                .andExpect(content().string(containsString(SamlApplicationConfig.FORMAT_PERSISTENT)))
                .andExpect(content().string(containsString(SamlApplicationConfig.FORMAT_TRANSIENT)))
                .andExpect(content().string(containsString("SingleLogoutService")))
                .andExpect(content().string(containsString(
                        "urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST")))
                .andExpect(content().string(containsString(
                        "Location=\"http://localhost:9001/application/saml/logout\"")));
    }

    @Test
    void metadataDoesNotContainPrivateKey() throws Exception {
        String privateKeyBase64 = Base64.getEncoder()
                .encodeToString(keyManager.key().privateKey().getEncoded());

        mockMvc.perform(get("/application/saml/metadata")
                        .with(request -> {
                            request.setScheme("http");
                            request.setServerName("localhost");
                            request.setServerPort(9001);
                            return request;
                        }))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(privateKeyBase64))))
                .andExpect(content().string(not(containsString("PRIVATE KEY"))));
    }

    @Test
    void publishesMultipleCertificatesWithActiveFirst() throws Exception {
        String activeCertificate = keyManager.certificateBase64();
        keyManager.rotate();
        String nextCertificate = keyManager.publishedIdpKeys().stream()
                .map(SamlSigningKeyManager.SamlIdpKey::certificateBase64)
                .filter(certificate -> !certificate.equals(activeCertificate))
                .findFirst()
                .orElseThrow();

        String metadata = mockMvc.perform(get("/application/saml/metadata")
                        .with(request -> {
                            request.setScheme("http");
                            request.setServerName("localhost");
                            request.setServerPort(9001);
                            return request;
                        }))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(metadata).contains(activeCertificate, nextCertificate);
        assertThat(metadata.split("<md:KeyDescriptor", -1)).hasSize(3);
        assertThat(metadata.indexOf(activeCertificate)).isLessThan(metadata.indexOf(nextCertificate));
    }
}
