package com.cu.identityhub.admin.application;

import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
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
 * 验证应用实例管理 API 的插件目录、列表、创建、详情、修改、启停、删除、系统应用保护和密钥保护。
 */
class ApplicationPluginInstanceAdminControllerTest {

    private ApplicationAdminTestFixture.InMemoryApplicationInstanceManagementService repository;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        repository = new ApplicationAdminTestFixture.InMemoryApplicationInstanceManagementService();
        ApplicationPluginInstanceAdminService service = ApplicationAdminTestFixture.service(
                repository, ApplicationAdminTestFixture.registry());
        mvc = ApplicationAdminTestFixture.mvc(service);
    }

    @Test
    void listsApplicationPluginsWithSchemas() throws Exception {
        mvc.perform(get("/api/admin/v1/application-plugins"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].applicationPluginId").value("oauth2"))
                .andExpect(jsonPath("$.data[0].schemaStatus").value("OK"))
                .andExpect(jsonPath("$.data[0].configSchema.fields.length()").value(4))
                .andExpect(jsonPath("$.data[1].applicationPluginId").value("oidc"))
                .andExpect(jsonPath("$.data[1].schemaStatus").value("OK"))
                .andExpect(jsonPath("$.data[1].configSchema.fields.length()").value(5));
    }

    @Test
    void createsOAuth2InstanceAndNeverReturnsSecret() throws Exception {
        mvc.perform(post("/api/admin/v1/application-plugin-instances")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApplicationAdminTestFixture.createBody(
                                "corp-oauth2", "oauth2", "corp_client", true, false,
                                ApplicationAdminTestFixture.oauth2Config("secret-1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.applicationPluginInstanceId").value("corp-oauth2"))
                .andExpect(jsonPath("$.data.applicationPluginInstanceKey").value("corp_client"))
                .andExpect(jsonPath("$.data.secretStates.clientSecret").value(true))
                .andExpect(jsonPath("$.data.configValues.clientSecret").doesNotExist())
                .andExpect(jsonPath("$.data.configValues.redirectUris[0]")
                        .value("https://sp.example.com/callback"));

        mvc.perform(get("/api/admin/v1/application-plugin-instances"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].applicationPluginInstanceId").value("corp-oauth2"))
                .andExpect(jsonPath("$.data[0].applicationPluginInstanceKey").value("corp_client"))
                .andExpect(jsonPath("$.data[0].configValues").doesNotExist());
    }

    @Test
    void includesDisabledInstancesInManagementList() throws Exception {
        mvc.perform(post("/api/admin/v1/application-plugin-instances")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApplicationAdminTestFixture.createBody(
                                "disabled-app", "oauth2", "disabled_client", false, false,
                                ApplicationAdminTestFixture.oauth2Config("secret-1"))))
                .andExpect(status().isOk());

        mvc.perform(get("/api/admin/v1/application-plugin-instances"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].enabled").value(false));

        assertThat(repository.findByApplicationPluginInstanceId("disabled-app")).isEmpty();
    }

    @Test
    void rejectsInvalidCreateRequests() throws Exception {
        mvc.perform(post("/api/admin/v1/application-plugin-instances")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApplicationAdminTestFixture.createBody(
                                "bad-plugin", "missing_plugin", "key", true, false,
                                ApplicationAdminTestFixture.oauth2Config("secret-1"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("APPLICATION_PLUGIN_NOT_FOUND"));

        mvc.perform(post("/api/admin/v1/application-plugin-instances")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApplicationAdminTestFixture.createBody(
                                "missing-secret", "oauth2", "missing_secret", true, false,
                                ApplicationAdminTestFixture.oauth2ConfigWithoutSecret())))
                .andExpect(status().isBadRequest())
                // 响应只回公共消息，字段级 detail（clientSecret: REQUIRED）只进服务端日志。
                .andExpect(jsonPath("$.message").value("Invalid application plugin instance configuration"));

        Map<String, Object> unknownField = ApplicationAdminTestFixture.oauth2Config("secret-1");
        unknownField.put("unknown", "value");
        mvc.perform(post("/api/admin/v1/application-plugin-instances")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApplicationAdminTestFixture.createBody(
                                "unknown-field", "oauth2", "unknown_field", true, false, unknownField)))
                .andExpect(status().isBadRequest())
                // 响应只回公共消息，字段级 detail 只进服务端日志。
                .andExpect(jsonPath("$.message").value("Invalid application plugin instance configuration"));

        mvc.perform(post("/api/admin/v1/application-plugin-instances")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApplicationAdminTestFixture.createBody(
                                "Invalid ID", "oauth2", "invalid_id", true, false,
                                ApplicationAdminTestFixture.oauth2Config("secret-1"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_APPLICATION_PLUGIN_INSTANCE_ID"));
    }

    @Test
    void rejectsDuplicateInstanceIdAndKey() throws Exception {
        createInstance("app-a", "oauth2", "same_key");

        mvc.perform(post("/api/admin/v1/application-plugin-instances")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApplicationAdminTestFixture.createBody(
                                "app-a", "oauth2", "other_key", true, false,
                                ApplicationAdminTestFixture.oauth2Config("secret-1"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("APPLICATION_PLUGIN_INSTANCE_ALREADY_EXISTS"));

        mvc.perform(post("/api/admin/v1/application-plugin-instances")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApplicationAdminTestFixture.createBody(
                                "app-b", "oauth2", "same_key", true, false,
                                ApplicationAdminTestFixture.oauth2Config("secret-1"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("APPLICATION_PLUGIN_INSTANCE_ALREADY_EXISTS"));

        // 不同插件允许复用同一实例键。
        createInstance("app-c", "oidc", "same_key");
    }

    @Test
    void updatesNameAndSupportsSecretKeepReplaceAndClear() throws Exception {
        createInstance("app-a", "oauth2", "client_a");

        Map<String, Object> keepSecret = ApplicationAdminTestFixture.oauth2Config("");
        mvc.perform(put("/api/admin/v1/application-plugin-instances/app-a")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApplicationAdminTestFixture.updateBody("Renamed", keepSecret)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Renamed"))
                .andExpect(jsonPath("$.data.secretStates.clientSecret").value(true));

        Map<String, Object> replaceSecret = ApplicationAdminTestFixture.oauth2Config("new-secret");
        mvc.perform(put("/api/admin/v1/application-plugin-instances/app-a")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApplicationAdminTestFixture.updateBody("Renamed", replaceSecret)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.secretStates.clientSecret").value(true));

        Map<String, Object> clearSecret = ApplicationAdminTestFixture.oauth2Config("unused");
        clearSecret.put("clientSecret", null);
        mvc.perform(put("/api/admin/v1/application-plugin-instances/app-a")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApplicationAdminTestFixture.updateBody("Renamed", clearSecret)))
                .andExpect(status().isBadRequest())
                // 响应只回公共消息，字段级 detail（clientSecret: REQUIRED）只进服务端日志。
                .andExpect(jsonPath("$.message").value("Invalid application plugin instance configuration"));
    }

    @Test
    void keepsIdentityAndKeyImmutable() throws Exception {
        createInstance("app-a", "oauth2", "client_a");

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("applicationPluginInstanceId", "app-b");
        body.put("name", "Renamed");
        body.put("configValues", ApplicationAdminTestFixture.oauth2Config(""));

        mvc.perform(put("/api/admin/v1/application-plugin-instances/app-a")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApplicationAdminTestFixture.MAPPER.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                // 响应只回公共消息，字段级 detail 只进服务端日志。
                .andExpect(jsonPath("$.message").value("Invalid application plugin instance configuration"));
    }

    @Test
    void enablesAndDisablesInstanceImmediately() throws Exception {
        createInstance("app-a", "oauth2", "client_a");

        mvc.perform(patch("/api/admin/v1/application-plugin-instances/app-a/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));

        assertThat(repository.findByApplicationPluginIdAndKey("oauth2", "client_a")).isEmpty();

        mvc.perform(patch("/api/admin/v1/application-plugin-instances/app-a/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(true));

        assertThat(repository.findByApplicationPluginIdAndKey("oauth2", "client_a")).isPresent();
    }

    @Test
    void protectsSystemApplicationFromDisableAndDelete() throws Exception {
        createInstance("identity-hub-admin", "oauth2", "identity-hub-admin");
        createInstance("app-a", "oauth2", "client_a");

        mvc.perform(patch("/api/admin/v1/application-plugin-instances/identity-hub-admin/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SYSTEM_APPLICATION_PROTECTED"));

        mvc.perform(delete("/api/admin/v1/application-plugin-instances/identity-hub-admin"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SYSTEM_APPLICATION_PROTECTED"));

        assertThat(repository.findByApplicationPluginInstanceIdIncludingDisabled("identity-hub-admin"))
                .isPresent();

        // 普通应用停用与删除不受保护影响。
        mvc.perform(patch("/api/admin/v1/application-plugin-instances/app-a/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));
    }

    @Test
    void protectsSystemApplicationFromEditAndBindingChange() throws Exception {
        createInstance("identity-hub-admin", "oauth2", "identity-hub-admin");
        createInstance("app-a", "oauth2", "client_a");
        String originalName = repository.findByApplicationPluginInstanceIdIncludingDisabled("identity-hub-admin")
                .orElseThrow().getName();

        mvc.perform(put("/api/admin/v1/application-plugin-instances/identity-hub-admin")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApplicationAdminTestFixture.updateBody(
                                "Renamed System", ApplicationAdminTestFixture.oauth2Config("secret-1"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SYSTEM_APPLICATION_PROTECTED"));

        mvc.perform(patch("/api/admin/v1/application-plugin-instances/identity-hub-admin/system")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"systemId\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SYSTEM_APPLICATION_PROTECTED"));

        ApplicationPluginInstanceBo systemInstance = repository
                .findByApplicationPluginInstanceIdIncludingDisabled("identity-hub-admin").orElseThrow();
        assertThat(systemInstance.getName()).isEqualTo(originalName);
        assertThat(systemInstance.getSystemId()).isNull();

        // 普通应用的编辑与绑定不受保护影响。
        mvc.perform(put("/api/admin/v1/application-plugin-instances/app-a")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApplicationAdminTestFixture.updateBody(
                                "Renamed A", ApplicationAdminTestFixture.oauth2Config(""))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Renamed A"));

        mvc.perform(patch("/api/admin/v1/application-plugin-instances/app-a/system")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"systemId\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.systemId").value(1));
    }

    @Test
    void excludesSystemApplicationsFromManagementList() throws Exception {
        createInstance("identity-hub-admin", "oauth2", "identity-hub-admin");
        createInstance("identity-hub-portal", "oauth2", "identity-hub-portal");
        createInstance("app-a", "oauth2", "client_a", false);

        mvc.perform(get("/api/admin/v1/application-plugin-instances"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].applicationPluginInstanceId").value("app-a"))
                .andExpect(jsonPath("$.data[0].enabled").value(false));

        // 系统应用授权页走专用列表接口，只返回系统应用。
        mvc.perform(get("/api/admin/v1/system-application-instances"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].applicationPluginInstanceId").value("identity-hub-admin"))
                .andExpect(jsonPath("$.data[1].applicationPluginInstanceId").value("identity-hub-portal"));
    }

    @Test
    void deletesInstancePermanently() throws Exception {
        createInstance("app-a", "oauth2", "client_a");

        mvc.perform(delete("/api/admin/v1/application-plugin-instances/app-a"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/admin/v1/application-plugin-instances/app-a"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("APPLICATION_PLUGIN_INSTANCE_NOT_FOUND"));

        mvc.perform(get("/api/admin/v1/application-plugin-instances"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void bindsAndClearsPermissionSystem() throws Exception {
        mvc.perform(post("/api/admin/v1/application-plugin-instances")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApplicationAdminTestFixture.createBody(
                                "bound-app", "oauth2", "bound_client", true, false, 1L,
                                ApplicationAdminTestFixture.oauth2Config("secret-1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.systemId").value(1));

        mvc.perform(patch("/api/admin/v1/application-plugin-instances/bound-app/system")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"systemId\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.systemId").value(org.hamcrest.Matchers.nullValue()));

        mvc.perform(patch("/api/admin/v1/application-plugin-instances/bound-app/system")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"systemId\":\"1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.systemId").value(1));
    }

    @Test
    void rejectsBuiltinOrDisabledPermissionSystemBinding() throws Exception {
        mvc.perform(post("/api/admin/v1/application-plugin-instances")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApplicationAdminTestFixture.createBody(
                                "builtin-app", "oauth2", "builtin_client", true, false, 2L,
                                ApplicationAdminTestFixture.oauth2Config("secret-1"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PERMISSION_SYSTEM_BINDING"));

        mvc.perform(post("/api/admin/v1/application-plugin-instances")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApplicationAdminTestFixture.createBody(
                                "disabled-app", "oauth2", "disabled_client", true, false, 3L,
                                ApplicationAdminTestFixture.oauth2Config("secret-1"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERMISSION_SYSTEM_DISABLED"));
    }

    @Test
    void updatesPermissionSystemBindingAlongsideName() throws Exception {
        createInstance("app-a", "oauth2", "client_a");

        mvc.perform(put("/api/admin/v1/application-plugin-instances/app-a")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApplicationAdminTestFixture.updateBody(
                                "Renamed", 1L, ApplicationAdminTestFixture.oauth2Config("secret-2"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Renamed"))
                .andExpect(jsonPath("$.data.systemId").value(1));
    }

    private void createInstance(String instanceId, String pluginId, String key) throws Exception {
        createInstance(instanceId, pluginId, key, true);
    }

    private void createInstance(String instanceId, String pluginId, String key, boolean enabled) throws Exception {
        mvc.perform(post("/api/admin/v1/application-plugin-instances")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApplicationAdminTestFixture.createBody(
                                instanceId, pluginId, key, enabled, false,
                                ApplicationAdminTestFixture.oauth2Config("secret-1"))))
                .andExpect(status().isOk());
    }
}
