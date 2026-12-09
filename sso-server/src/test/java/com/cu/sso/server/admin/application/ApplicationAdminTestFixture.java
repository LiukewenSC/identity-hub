package com.cu.sso.server.admin.application;

import com.cu.sso.application.core.ApplicationPlugin;
import com.cu.sso.application.core.ApplicationPluginRegistry;
import com.cu.sso.application.core.DefaultApplicationPluginRegistry;
import com.cu.sso.application.core.model.ApplicationAuthorizeRequest;
import com.cu.sso.application.core.model.ApplicationPluginInstanceView;
import com.cu.sso.application.core.model.ApplicationSessionView;
import com.cu.sso.application.core.model.CrossSiteRedirectDirective;
import com.cu.sso.server.admin.application.schema.ApplicationPluginConfigSchemaCatalog;
import com.cu.sso.server.admin.pluginconfig.PluginConfigAttributesCodec;
import com.cu.sso.server.web.error.GlobalExceptionHandler;
import com.cu.sso.server.application.domain.ApplicationPluginInstance;
import com.cu.sso.server.application.repository.ApplicationPluginInstanceRepository;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.ObjectMapper;

/**
 * 应用管理接口测试夹具：用内存仓储和真实 schema catalog 构造服务与 MockMvc。
 */
final class ApplicationAdminTestFixture {

    static final ObjectMapper MAPPER = new ObjectMapper();

    private ApplicationAdminTestFixture() {
    }

    static ApplicationPluginRegistry registry() {
        return new DefaultApplicationPluginRegistry(List.of(
                new TestApplicationPlugin("oauth2", "OAuth2"),
                new TestApplicationPlugin("oidc", "OIDC")));
    }

    static ApplicationPluginInstanceAdminService service(InMemoryApplicationPluginInstanceRepository repository,
                                                         ApplicationPluginRegistry registry) {
        ApplicationPluginConfigSchemaCatalog catalog = new ApplicationPluginConfigSchemaCatalog(registry, MAPPER);
        return new ApplicationPluginInstanceAdminService(
                repository, registry, catalog, new PluginConfigAttributesCodec(MAPPER));
    }

    static MockMvc mvc(ApplicationPluginInstanceAdminService service) {
        return MockMvcBuilders.standaloneSetup(new ApplicationPluginInstanceAdminController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    static String createBody(String instanceId,
                             String pluginId,
                             String instanceKey,
                             Boolean enabled,
                             Boolean defaultApplication,
                             Map<String, Object> configValues) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("applicationPluginInstanceId", instanceId);
        body.put("applicationPluginId", pluginId);
        body.put("applicationPluginInstanceKey", instanceKey);
        body.put("name", "Application " + instanceId);
        body.put("enabled", enabled);
        body.put("defaultApplication", defaultApplication);
        body.put("configValues", configValues);
        return MAPPER.writeValueAsString(body);
    }

    static String updateBody(String name, Map<String, Object> configValues) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("configValues", configValues);
        return MAPPER.writeValueAsString(body);
    }

    static Map<String, Object> oauth2Config(String clientSecret) {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("clientSecret", clientSecret);
        config.put("redirectUris", List.of("https://sp.example.com/callback"));
        config.put("scopes", List.of("openid", "profile"));
        return config;
    }

    static Map<String, Object> oauth2ConfigWithoutSecret() {
        Map<String, Object> config = oauth2Config("unused");
        config.remove("clientSecret");
        return config;
    }

    static final class TestApplicationPlugin implements ApplicationPlugin {

        private final String pluginId;
        private final String displayName;

        private TestApplicationPlugin(String pluginId, String displayName) {
            this.pluginId = pluginId;
            this.displayName = displayName;
        }

        @Override
        public String applicationPluginId() {
            return pluginId;
        }

        @Override
        public String displayName() {
            return displayName;
        }

        @Override
        public ApplicationAuthorizeRequest parseAuthorizationRequest(
                ApplicationPluginInstanceView application, Map<String, String> parameters) {
            throw new UnsupportedOperationException();
        }

        @Override
        public CrossSiteRedirectDirective finishAuthorization(ApplicationSessionView session) {
            throw new UnsupportedOperationException();
        }
    }

    static final class InMemoryApplicationPluginInstanceRepository
            implements ApplicationPluginInstanceRepository {

        private final Map<String, ApplicationPluginInstance> byInstanceId = new LinkedHashMap<>();

        @Override
        public List<ApplicationPluginInstance> findAllIncludingDisabled() {
            return byInstanceId.values().stream()
                    .sorted(Comparator.comparing(ApplicationPluginInstance::getName)
                            .thenComparing(ApplicationPluginInstance::getApplicationPluginInstanceId))
                    .toList();
        }

        @Override
        public Optional<ApplicationPluginInstance> findByApplicationPluginInstanceIdIncludingDisabled(
                String applicationPluginInstanceId) {
            return Optional.ofNullable(byInstanceId.get(applicationPluginInstanceId));
        }

        @Override
        public Optional<ApplicationPluginInstance> findByApplicationPluginInstanceId(
                String applicationPluginInstanceId) {
            return Optional.ofNullable(byInstanceId.get(applicationPluginInstanceId))
                    .filter(ApplicationPluginInstance::isEnabled);
        }

        @Override
        public Optional<ApplicationPluginInstance> findByApplicationPluginIdAndKey(
                String applicationPluginId, String applicationPluginInstanceKey) {
            return byInstanceId.values().stream()
                    .filter(ApplicationPluginInstance::isEnabled)
                    .filter(instance -> instance.getApplicationPluginId().equals(applicationPluginId))
                    .filter(instance -> instance.getApplicationPluginInstanceKey().equals(applicationPluginInstanceKey))
                    .findFirst();
        }

        @Override
        public Optional<ApplicationPluginInstance> findDefault() {
            return byInstanceId.values().stream()
                    .filter(ApplicationPluginInstance::isEnabled)
                    .filter(ApplicationPluginInstance::isDefault)
                    .findFirst();
        }

        @Override
        public boolean existsByApplicationPluginInstanceId(String applicationPluginInstanceId) {
            return byInstanceId.containsKey(applicationPluginInstanceId);
        }

        @Override
        public boolean existsByApplicationPluginIdAndKey(String applicationPluginId,
                                                         String applicationPluginInstanceKey) {
            return byInstanceId.values().stream()
                    .anyMatch(instance -> instance.getApplicationPluginId().equals(applicationPluginId)
                            && instance.getApplicationPluginInstanceKey().equals(applicationPluginInstanceKey));
        }

        @Override
        public void insert(ApplicationPluginInstance instance) {
            byInstanceId.put(instance.getApplicationPluginInstanceId(), instance);
        }

        @Override
        public void update(ApplicationPluginInstance instance) {
            byInstanceId.put(instance.getApplicationPluginInstanceId(), instance);
        }

        @Override
        public void updateEnabled(String applicationPluginInstanceId, boolean enabled) {
            ApplicationPluginInstance instance = byInstanceId.get(applicationPluginInstanceId);
            if (instance != null) {
                instance.setEnabled(enabled);
            }
        }

        @Override
        public void clearDefault() {
            byInstanceId.values().forEach(instance -> instance.setDefault(false));
        }

        @Override
        public void updateDefault(String applicationPluginInstanceId, boolean defaultApplication) {
            ApplicationPluginInstance instance = byInstanceId.get(applicationPluginInstanceId);
            if (instance != null) {
                instance.setDefault(defaultApplication);
            }
        }

        @Override
        public void deleteByInstanceId(String applicationPluginInstanceId) {
            byInstanceId.remove(applicationPluginInstanceId);
        }

        List<ApplicationPluginInstance> all() {
            return List.copyOf(byInstanceId.values());
        }
    }
}
