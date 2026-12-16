package com.cu.identityhub.admin.authentication;

import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证管理 API 的插件目录、列表、创建、详情、修改、启停、删除、密钥保护和不可变身份。
 */
class AuthenticationSourceAdminControllerTest {

    private AdminTestFixture.InMemoryInstanceRepository repository;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        repository = new AdminTestFixture.InMemoryInstanceRepository();
        AuthenticationSourceAdminService service = AdminTestFixture.service(repository, AdminTestFixture.registry());
        mvc = AdminTestFixture.mvc(service);
    }

    @Test
    void listsPluginsWithSchemas() throws Exception {
        mvc.perform(get("/api/admin/v1/authentication-plugins"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[0].authenticationPluginId").value("system_plugin_email_code"))
                .andExpect(jsonPath("$.data[0].schemaStatus").value("OK"))
                .andExpect(jsonPath("$.data[0].configSchema.fields.length()").value(15))
                .andExpect(jsonPath("$.data[1].authenticationPluginId").value("system_plugin_oidc"))
                .andExpect(jsonPath("$.data[1].schemaStatus").value("OK"))
                .andExpect(jsonPath("$.data[1].configSchema.fields.length()").value(5))
                .andExpect(jsonPath("$.data[2].authenticationPluginId").value("system_plugin_password"))
                .andExpect(jsonPath("$.data[2].configSchema.fields.length()").value(0))
                .andExpect(jsonPath("$.data[3].authenticationPluginId").value("system_plugin_saml"))
                .andExpect(jsonPath("$.data[3].schemaStatus").value("OK"))
                .andExpect(jsonPath("$.data[3].configSchema.fields.length()").value(7));
    }

    @Test
    void createsOidcSourceAndNeverReturnsSecret() throws Exception {
        mvc.perform(post("/api/admin/v1/authentication-sources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AdminTestFixture.createBody("corp-oidc", "system_plugin_oidc", true,
                                AdminTestFixture.oidcConfig("secret-1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.authenticationPluginInstanceId").value("corp-oidc"))
                .andExpect(jsonPath("$.data.secretStates.clientSecret").value(true))
                .andExpect(jsonPath("$.data.configValues.clientSecret").doesNotExist())
                .andExpect(jsonPath("$.data.configValues.issuer").value("https://idp.example.com"));

        mvc.perform(get("/api/admin/v1/authentication-sources"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].authenticationPluginInstanceId").value("corp-oidc"))
                .andExpect(jsonPath("$.data[0].configValues").doesNotExist());
    }

    @Test
    void includesDisabledSourcesInManagementListButNotPublicList() throws Exception {
        mvc.perform(post("/api/admin/v1/authentication-sources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AdminTestFixture.createBody("disabled-source", "system_plugin_oidc", false,
                                AdminTestFixture.oidcConfig("secret-1"))))
                .andExpect(status().isOk());

        mvc.perform(get("/api/admin/v1/authentication-sources"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].enabled").value(false));

        assertThat(repository.findAll()).isEmpty();
    }

    @Test
    void rejectsInvalidCreateRequests() throws Exception {
        mvc.perform(post("/api/admin/v1/authentication-sources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AdminTestFixture.createBody("bad-plugin", "missing_plugin", true,
                                AdminTestFixture.oidcConfig("secret-1"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PLUGIN_NOT_FOUND"));

        mvc.perform(post("/api/admin/v1/authentication-sources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AdminTestFixture.createBody("missing-secret", "system_plugin_oidc", true,
                                AdminTestFixture.oidcConfigWithoutSecret())))
                .andExpect(status().isBadRequest())
                // 响应只回公共消息，字段级 detail（clientSecret: REQUIRED）只进服务端日志。
                .andExpect(jsonPath("$.message").value("Authentication source configuration is invalid"));

        Map<String, Object> unknownField = AdminTestFixture.oidcConfig("secret-1");
        unknownField.put("unknown", "value");
        mvc.perform(post("/api/admin/v1/authentication-sources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AdminTestFixture.createBody("unknown-field", "system_plugin_oidc", true, unknownField)))
                .andExpect(status().isBadRequest())
                // 响应只回公共消息，字段级 detail 只进服务端日志。
                .andExpect(jsonPath("$.message").value("Authentication source configuration is invalid"));

        mvc.perform(post("/api/admin/v1/authentication-sources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AdminTestFixture.createBody("Invalid ID", "system_plugin_oidc", true,
                                AdminTestFixture.oidcConfig("secret-1"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_AUTHENTICATION_SOURCE_ID"));
    }

    @Test
    void rejectsDuplicateInstanceId() throws Exception {
        String body = AdminTestFixture.createBody("duplicate", "system_plugin_oidc", true,
                AdminTestFixture.oidcConfig("secret-1"));

        mvc.perform(post("/api/admin/v1/authentication-sources")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        mvc.perform(post("/api/admin/v1/authentication-sources")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_SOURCE_ALREADY_EXISTS"));
    }

    @Test
    void createsEmailSourceWithWriteOnlyPasswordAndClearsOptionalSecret() throws Exception {
        mvc.perform(post("/api/admin/v1/authentication-sources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AdminTestFixture.createBody("corp-email", "system_plugin_email_code", true,
                                AdminTestFixture.emailCodeConfig("smtp-secret"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.secretStates.smtpPassword").value(true))
                .andExpect(jsonPath("$.data.configValues.smtpPassword").doesNotExist())
                .andExpect(jsonPath("$.data.configValues.smtpHost").value("smtp.example.com"));

        mvc.perform(put("/api/admin/v1/authentication-sources/corp-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AdminTestFixture.updateBody(AdminTestFixture.emailCodeConfig(""))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.secretStates.smtpPassword").value(true));
        assertThat(storedAttributes("corp-email")).contains("\"smtpPassword\":\"smtp-secret\"");

        Map<String, Object> clearPassword = AdminTestFixture.emailCodeConfig("ignored");
        clearPassword.put("smtpPassword", null);
        mvc.perform(put("/api/admin/v1/authentication-sources/corp-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AdminTestFixture.updateBody(clearPassword)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.secretStates.smtpPassword").value(false));
        assertThat(storedAttributes("corp-email")).doesNotContain("smtpPassword");
    }

    @Test
    void createsSamlSourceAndReturnsCertificateWithoutRawAttributes() throws Exception {
        mvc.perform(post("/api/admin/v1/authentication-sources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AdminTestFixture.createBody("corp-saml", "system_plugin_saml", true,
                                AdminTestFixture.samlConfig())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.configValues.idpEntityId").value("idp-demo3"))
                .andExpect(jsonPath("$.data.configValues.idpCertificate").value("test-certificate"))
                .andExpect(jsonPath("$.data.secretStates.idpCertificate").doesNotExist());

        assertThat(storedAttributes("corp-saml"))
                .contains("\"spEntityId\":\"identity-hub-sp\"")
                .contains("\"idpCertificate\":\"test-certificate\"");
    }

    @Test
    void updateKeepsReplacesAndRejectsSecretClear() throws Exception {
        createDefaultSource();

        mvc.perform(put("/api/admin/v1/authentication-sources/corp-oidc")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AdminTestFixture.updateBody(AdminTestFixture.oidcConfig(""))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.secretStates.clientSecret").value(true));
        assertThat(storedAttributes()).contains("\"clientSecret\":\"secret-1\"");

        mvc.perform(put("/api/admin/v1/authentication-sources/corp-oidc")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AdminTestFixture.updateBody(AdminTestFixture.oidcConfig("secret-2"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Source Updated"));
        assertThat(storedAttributes()).contains("\"clientSecret\":\"secret-2\"");

        Map<String, Object> clearSecret = AdminTestFixture.oidcConfig("ignored");
        clearSecret.put("clientSecret", null);
        mvc.perform(put("/api/admin/v1/authentication-sources/corp-oidc")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AdminTestFixture.updateBody(clearSecret)))
                .andExpect(status().isBadRequest())
                // 响应只回公共消息，字段级 detail（clientSecret: REQUIRED）只进服务端日志。
                .andExpect(jsonPath("$.message").value("Authentication source configuration is invalid"));
        assertThat(storedAttributes()).contains("\"clientSecret\":\"secret-2\"");
    }

    @Test
    void rejectsAttemptToChangeImmutableIdentity() throws Exception {
        createDefaultSource();

        mvc.perform(put("/api/admin/v1/authentication-sources/corp-oidc")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"authenticationPluginInstanceId\":\"other\"}"))
                .andExpect(status().isBadRequest())
                // 响应只回公共消息，字段级 detail 只进服务端日志。
                .andExpect(jsonPath("$.message").value("Authentication source configuration is invalid"));

        mvc.perform(put("/api/admin/v1/authentication-sources/corp-oidc")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"authenticationPluginId\":\"system_plugin_password\"}"))
                .andExpect(status().isBadRequest())
                // 响应只回公共消息，字段级 detail 只进服务端日志。
                .andExpect(jsonPath("$.message").value("Authentication source configuration is invalid"));
    }

    @Test
    void detailHidesAndUpdatePreservesUnknownStoredKeys() throws Exception {
        createDefaultSource();
        AuthenticationPluginInstanceBo stored = repository.findByAuthenticationPluginInstanceId("corp-oidc").orElseThrow();
        Map<String, Object> attributes = new LinkedHashMap<>(AdminTestFixture.oidcConfig("secret-1"));
        attributes.put("legacy", "keep");
        stored.setAuthPluginAttributes(AdminTestFixture.MAPPER.writeValueAsString(attributes));
        repository.update(stored);

        mvc.perform(get("/api/admin/v1/authentication-sources/corp-oidc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.configValues.legacy").doesNotExist());

        mvc.perform(put("/api/admin/v1/authentication-sources/corp-oidc")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AdminTestFixture.updateBody(AdminTestFixture.oidcConfig("secret-2"))))
                .andExpect(status().isOk());

        assertThat(storedAttributes()).contains("\"legacy\":\"keep\"").contains("\"clientSecret\":\"secret-2\"");
    }

    @Test
    void enablesDisablesAndDeletesSource() throws Exception {
        createDefaultSource();

        mvc.perform(patch("/api/admin/v1/authentication-sources/corp-oidc/enabled")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));
        assertThat(repository.findAll()).isEmpty();

        mvc.perform(patch("/api/admin/v1/authentication-sources/corp-oidc/enabled")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(true));

        mvc.perform(delete("/api/admin/v1/authentication-sources/corp-oidc"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/admin/v1/authentication-sources/corp-oidc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND"));
    }

    private void createDefaultSource() throws Exception {
        mvc.perform(post("/api/admin/v1/authentication-sources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AdminTestFixture.createBody("corp-oidc", "system_plugin_oidc", true,
                                AdminTestFixture.oidcConfig("secret-1"))))
                .andExpect(status().isOk());
    }

    private String storedAttributes() {
        return storedAttributes("corp-oidc");
    }

    private String storedAttributes(String instanceId) {
        return repository.findByAuthenticationPluginInstanceId(instanceId)
                .orElseThrow()
                .getAuthPluginAttributes();
    }
}
