package com.cu.identityhub.admin.authentication;

import com.cu.identityhub.plugin.authentication.core.AuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.DefaultPluginRegistry;
import com.cu.identityhub.plugin.authentication.core.PluginRegistry;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthType;
import com.cu.identityhub.admin.authentication.schema.PluginConfigSchemaCatalog;
import com.cu.identityhub.admin.pluginconfig.PluginConfigAttributesCodec;
import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.authentication.AuthenticationSourceManagementService;
import com.cu.identityhub.host.authentication.CreateAuthenticationSourceCommand;
import com.cu.identityhub.host.authentication.UpdateAuthenticationSourceCommand;
import com.cu.identityhub.host.authentication.error.AuthenticationSourceErrors;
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
 * 避免测试依赖外部数据库文件，同时保留与生产一致的 schema 校验路径。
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
                repository, registry, catalog, new PluginConfigAttributesCodec(MAPPER),
                org.mockito.Mockito.mock(com.cu.identityhub.host.file.FileStorageService.class));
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

    /**
     * 管理服务内存替身：仅模拟存储与契约级拒绝（存在性/不可变/未找到），
     * 域规则的真实实现由 authentication-impl 的单元测试覆盖。
     */
    static final class InMemoryInstanceRepository implements AuthenticationSourceManagementService {

        private final Map<String, AuthenticationPluginInstanceBo> byInstanceId = new LinkedHashMap<>();
        private long nextId = 1L;

        @Override
        public List<AuthenticationPluginInstanceBo> listAllIncludingDisabled() {
            return byInstanceId.values().stream()
                    .sorted(Comparator.comparingInt(AuthenticationPluginInstanceBo::getDisplayOrder)
                            .thenComparing(AuthenticationPluginInstanceBo::getName))
                    .toList();
        }

        @Override
        public Optional<AuthenticationPluginInstanceBo> findByIdIncludingDisabled(String instanceId) {
            return Optional.ofNullable(byInstanceId.get(instanceId));
        }

        @Override
        public AuthenticationPluginInstanceBo create(CreateAuthenticationSourceCommand command) {
            if (byInstanceId.containsKey(command.authenticationPluginInstanceId())) {
                throw new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_SOURCE_ALREADY_EXISTS,
                        "authenticationPluginInstanceId: ALREADY_EXISTS");
            }
            AuthenticationPluginInstanceBo instance = new AuthenticationPluginInstanceBo();
            instance.setId(nextId++);
            instance.setAuthenticationPluginInstanceId(command.authenticationPluginInstanceId());
            instance.setAuthenticationPluginId(command.authenticationPluginId());
            instance.setName(command.name());
            instance.setSecurityLevel(command.securityLevel());
            instance.setEnabled(command.enabled());
            instance.setDisplayOrder(command.displayOrder());
            instance.setAuthPluginAttributes(command.authPluginAttributes());
            instance.setUserFieldMapping(command.userFieldMapping());
            byInstanceId.put(instance.getAuthenticationPluginInstanceId(), instance);
            return instance;
        }

        @Override
        public AuthenticationPluginInstanceBo update(String instanceId, UpdateAuthenticationSourceCommand command) {
            AuthenticationPluginInstanceBo instance = load(instanceId);
            if (command.requestedAuthenticationPluginInstanceId() != null
                    && !command.requestedAuthenticationPluginInstanceId().equals(instanceId)) {
                throw new BusinessException(AuthenticationSourceErrors.INVALID_AUTHENTICATION_SOURCE_ID,
                        "authenticationPluginInstanceId: IMMUTABLE");
            }
            if (command.requestedAuthenticationPluginId() != null
                    && !command.requestedAuthenticationPluginId().equals(instance.getAuthenticationPluginId())) {
                throw new BusinessException(AuthenticationSourceErrors.INVALID_AUTHENTICATION_SOURCE_ID,
                        "authenticationPluginId: IMMUTABLE");
            }
            if (command.name() != null) {
                instance.setName(command.name());
            }
            if (command.securityLevel() != null) {
                instance.setSecurityLevel(command.securityLevel());
            }
            if (command.displayOrder() != null) {
                instance.setDisplayOrder(command.displayOrder());
            }
            if (command.userFieldMapping() != null) {
                instance.setUserFieldMapping(command.userFieldMapping());
            }
            if (command.authPluginAttributes() != null) {
                instance.setAuthPluginAttributes(command.authPluginAttributes());
            }
            return instance;
        }

        @Override
        public AuthenticationPluginInstanceBo setEnabled(String instanceId, boolean enabled) {
            AuthenticationPluginInstanceBo instance = load(instanceId);
            instance.setEnabled(enabled);
            return instance;
        }

        @Override
        public AuthenticationPluginInstanceBo setIconFileId(String instanceId, Long iconFileId) {
            AuthenticationPluginInstanceBo instance = load(instanceId);
            instance.setIconFileId(iconFileId);
            return instance;
        }

        @Override
        public void updatePluginAttributes(String instanceId, String attributes) {
            AuthenticationPluginInstanceBo instance = byInstanceId.get(instanceId);
            if (instance != null) {
                instance.setAuthPluginAttributes(attributes);
            }
        }

        @Override
        public void delete(String instanceId) {
            load(instanceId);
            byInstanceId.remove(instanceId);
        }

        List<AuthenticationPluginInstanceBo> findAll() {
            return byInstanceId.values().stream()
                    .filter(AuthenticationPluginInstanceBo::isEnabled)
                    .sorted(Comparator.comparingInt(AuthenticationPluginInstanceBo::getDisplayOrder))
                    .toList();
        }

        Optional<AuthenticationPluginInstanceBo> findByAuthenticationPluginInstanceId(String instanceId) {
            return Optional.ofNullable(byInstanceId.get(instanceId));
        }

        void update(AuthenticationPluginInstanceBo instance) {
            byInstanceId.put(instance.getAuthenticationPluginInstanceId(), instance);
        }

        List<AuthenticationPluginInstanceBo> all() {
            return new ArrayList<>(byInstanceId.values());
        }

        private AuthenticationPluginInstanceBo load(String instanceId) {
            AuthenticationPluginInstanceBo instance = byInstanceId.get(instanceId);
            if (instance == null) {
                throw new BusinessException(
                        AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND);
            }
            return instance;
        }
    }
}
