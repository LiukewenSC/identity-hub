package com.cu.sso.server.admin.authentication;

import com.cu.sso.plugin.core.AuthenticationPlugin;
import com.cu.sso.plugin.core.DefaultPluginRegistry;
import com.cu.sso.plugin.core.PluginRegistry;
import com.cu.sso.plugin.core.model.AuthenticationPluginInstanceView;
import com.cu.sso.plugin.core.model.AuthType;
import com.cu.sso.server.admin.authentication.schema.PluginConfigSchemaCatalog;
import com.cu.sso.server.admin.pluginconfig.PluginConfigAttributesCodec;
import com.cu.sso.server.web.error.GlobalExceptionHandler;
import com.cu.sso.server.authentication.domain.AuthenticationPluginInstance;
import com.cu.sso.server.authentication.repository.AuthenticationPluginInstanceRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 管理接口测试夹具：用内存仓储和真实 schema catalog 构造服务与 MockMvc，
 * 避免测试依赖外部 SQLite 文件，同时保留与生产一致的 schema 校验路径。
 */
final class AdminTestFixture {

    static final ObjectMapper MAPPER = new ObjectMapper();

    private AdminTestFixture() {
    }

    static PluginRegistry registry() {
        return new DefaultPluginRegistry(List.of(
                new TestPlugin("system_plugin_oidc", "OIDC Login", AuthType.REDIRECT),
                new TestPlugin("system_plugin_password", "Password Login", AuthType.INLINE),
                new TestPlugin("system_plugin_email_code", "Email Login", AuthType.INLINE),
                new TestPlugin("system_plugin_saml", "SAML Login", AuthType.REDIRECT)));
    }

    static AuthenticationSourceAdminService service(InMemoryInstanceRepository repository,
                                                   PluginRegistry registry) {
        PluginConfigSchemaCatalog catalog = new PluginConfigSchemaCatalog(registry, MAPPER);
        return new AuthenticationSourceAdminService(
                repository, registry, catalog, new PluginConfigAttributesCodec(MAPPER));
    }

    static MockMvc mvc(AuthenticationSourceAdminService service) {
        return MockMvcBuilders.standaloneSetup(new AuthenticationSourceAdminController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    static String createBody(String instanceId, String pluginId, Boolean enabled,
                             Map<String, Object> configValues) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("authenticationPluginInstanceId", instanceId);
        body.put("authenticationPluginId", pluginId);
        body.put("name", "Source " + instanceId);
        body.put("securityLevel", 5);
        body.put("displayOrder", 1);
        body.put("enabled", enabled);
        body.put("userFieldMapping", "username");
        body.put("configValues", configValues);
        return MAPPER.writeValueAsString(body);
    }

    static String updateBody(Map<String, Object> configValues) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", "Source Updated");
        body.put("securityLevel", 4);
        body.put("displayOrder", 2);
        body.put("userFieldMapping", "email");
        body.put("configValues", configValues);
        return MAPPER.writeValueAsString(body);
    }

    static Map<String, Object> oidcConfig(String clientSecret) {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("issuer", "https://idp.example.com");
        config.put("clientId", "client");
        config.put("clientSecret", clientSecret);
        config.put("redirectUri", "https://sso.example.com/callback");
        config.put("scopes", List.of("openid", "profile"));
        return config;
    }

    static Map<String, Object> oidcConfigWithoutSecret() {
        Map<String, Object> config = oidcConfig("unused");
        config.remove("clientSecret");
        return config;
    }

    static Map<String, Object> emailCodeConfig(String smtpPassword) {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("smtpHost", "smtp.example.com");
        config.put("smtpPort", 587);
        config.put("smtpSsl", false);
        config.put("smtpUsername", "noreply@example.com");
        config.put("smtpPassword", smtpPassword);
        config.put("fromAddress", "noreply@example.com");
        config.put("fromName", "Identity Hub");
        return config;
    }

    static Map<String, Object> samlConfig() {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("idpEntityId", "idp-demo3");
        config.put("idpSsoUrl", "http://localhost:9010/saml/sso");
        config.put("spEntityId", "identity-hub-sp");
        config.put("acsUrl", "http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback");
        config.put("idpCertificate", "test-certificate");
        config.put("nameIdFormat", "urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified");
        config.put("displayNameAttribute", "displayName");
        return config;
    }

    static final class TestPlugin implements AuthenticationPlugin {

        private final String pluginId;
        private final String displayName;
        private final AuthType authType;

        private TestPlugin(String pluginId, String displayName, AuthType authType) {
            this.pluginId = pluginId;
            this.displayName = displayName;
            this.authType = authType;
        }

        @Override
        public String authenticationPluginId() {
            return pluginId;
        }

        @Override
        public String displayName() {
            return displayName;
        }

        @Override
        public AuthType authType() {
            return authType;
        }

        @Override
        public String buildAuthUrl(AuthenticationPluginInstanceView instanceView, String traceId, String redirectUri) {
            return "";
        }
    }

    static final class InMemoryInstanceRepository implements AuthenticationPluginInstanceRepository {

        private final Map<String, AuthenticationPluginInstance> byInstanceId = new LinkedHashMap<>();

        @Override
        public List<AuthenticationPluginInstance> findAll() {
            return byInstanceId.values().stream()
                    .filter(AuthenticationPluginInstance::isEnabled)
                    .sorted(Comparator.comparingInt(AuthenticationPluginInstance::getDisplayOrder))
                    .toList();
        }

        @Override
        public List<AuthenticationPluginInstance> findAllIncludingDisabled() {
            return byInstanceId.values().stream()
                    .sorted(Comparator.comparingInt(AuthenticationPluginInstance::getDisplayOrder)
                            .thenComparing(AuthenticationPluginInstance::getName))
                    .toList();
        }

        @Override
        public Optional<AuthenticationPluginInstance> findByAuthenticationPluginInstanceId(String instanceId) {
            return Optional.ofNullable(byInstanceId.get(instanceId));
        }

        @Override
        public Optional<AuthenticationPluginInstance> findByAuthenticationPluginInstanceUuid(String uuid) {
            return byInstanceId.values().stream()
                    .filter(instance -> instance.getAuthenticationPluginInstanceUuid().equals(uuid))
                    .findFirst();
        }

        @Override
        public void updateAuthPluginAttributes(String instanceId, String attributes) {
            AuthenticationPluginInstance instance = byInstanceId.get(instanceId);
            if (instance != null) {
                instance.setAuthPluginAttributes(attributes);
            }
        }

        @Override
        public void insert(AuthenticationPluginInstance instance) {
            byInstanceId.put(instance.getAuthenticationPluginInstanceId(), instance);
        }

        @Override
        public void update(AuthenticationPluginInstance instance) {
            byInstanceId.values().stream()
                    .filter(existing -> existing.getAuthenticationPluginInstanceUuid()
                            .equals(instance.getAuthenticationPluginInstanceUuid()))
                    .findFirst()
                    .ifPresent(existing -> byInstanceId.put(existing.getAuthenticationPluginInstanceId(), instance));
        }

        @Override
        public void updateEnabled(String instanceId, boolean enabled) {
            AuthenticationPluginInstance instance = byInstanceId.get(instanceId);
            if (instance != null) {
                instance.setEnabled(enabled);
            }
        }

        @Override
        public void deleteByInstanceId(String instanceId) {
            byInstanceId.remove(instanceId);
        }

        @Override
        public boolean existsByInstanceId(String instanceId) {
            return byInstanceId.containsKey(instanceId);
        }

        List<AuthenticationPluginInstance> all() {
            return new ArrayList<>(byInstanceId.values());
        }
    }
}
