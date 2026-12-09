package com.cu.sso.application.saml;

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

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证 IdP metadata 的端点、entityID、签名证书与不发布 SLO。
 *
 * @author kewen
 * @since 2026-12-07
 */
class SamlMetadataControllerTest {

    @TempDir
    Path tempDir;

    private SamlIdpKeyService keyService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        keyService = new SamlIdpKeyService(SamlTestSupport.stateStore(), new ObjectMapper());
        mockMvc = MockMvcBuilders
                .standaloneSetup(new SamlMetadataController(keyService))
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
                .andExpect(content().string(containsString(keyService.certificateBase64())))
                .andExpect(content().string(containsString(SamlApplicationConfig.FORMAT_UNSPECIFIED)))
                .andExpect(content().string(containsString(SamlApplicationConfig.FORMAT_EMAIL_ADDRESS)))
                .andExpect(content().string(containsString(SamlApplicationConfig.FORMAT_PERSISTENT)))
                .andExpect(content().string(containsString(SamlApplicationConfig.FORMAT_TRANSIENT)))
                .andExpect(content().string(not(containsString("SingleLogoutService"))));
    }

    @Test
    void metadataDoesNotContainPrivateKey() throws Exception {
        String privateKeyBase64 = Base64.getEncoder()
                .encodeToString(keyService.key().privateKey().getEncoded());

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
}
