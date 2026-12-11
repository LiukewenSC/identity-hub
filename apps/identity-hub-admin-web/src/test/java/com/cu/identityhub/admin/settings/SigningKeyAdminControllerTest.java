package com.cu.identityhub.admin.settings;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证签名密钥管理 API 的列表、生命周期操作、紧急原因校验和私钥保护。
 *
 * @author kewen
 * @since 2026-12-10
 */
class SigningKeyAdminControllerTest {

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = SigningKeyAdminTestFixture.mvc(SigningKeyAdminTestFixture.service(
                new SigningKeyAdminTestFixture.FakeKeyManager()));
    }

    @Test
    void listsSigningKeysWithoutPrivateMaterial() throws Exception {
        mvc.perform(get("/api/admin/v1/signing-keys"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].pluginId").value("oidc"))
                .andExpect(jsonPath("$.data[0].pluginDisplayName").value("OpenID Connect"))
                .andExpect(jsonPath("$.data[0].keys.length()").value(2))
                .andExpect(jsonPath("$.data[0].keys[0].publicMaterial").value("public-active"))
                .andExpect(jsonPath("$.data[0].keys[0].privateMaterial").doesNotExist())
                .andExpect(jsonPath("$.data[0].keys[0].material").doesNotExist());
    }

    @Test
    void rotatesAndActivatesKey() throws Exception {
        mvc.perform(post("/api/admin/v1/signing-keys/oidc/rotate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("NEXT"))
                .andExpect(jsonPath("$.data.keyId").value("rotated"));

        mvc.perform(post("/api/admin/v1/signing-keys/oidc/next/activate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
    }

    @Test
    void disablesAndDestroysKey() throws Exception {
        mvc.perform(post("/api/admin/v1/signing-keys/oidc/next/disable"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISABLED"));

        mvc.perform(delete("/api/admin/v1/signing-keys/oidc/next"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DESTROYED"));
    }

    @Test
    void emergencyRotatesWithReason() throws Exception {
        mvc.perform(post("/api/admin/v1/signing-keys/oidc/emergency-rotate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"PRIVATE_KEY_LEAK\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.reason").value("PRIVATE_KEY_LEAK"));
    }

    @Test
    void rejectsEmergencyRotationWithoutReason() throws Exception {
        mvc.perform(post("/api/admin/v1/signing-keys/oidc/emergency-rotate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SIGNING_KEY_REASON_REQUIRED"));
    }
}
