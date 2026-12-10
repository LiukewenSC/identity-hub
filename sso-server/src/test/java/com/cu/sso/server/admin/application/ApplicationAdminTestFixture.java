package com.cu.sso.server.admin.application;

import com.cu.sso.application.core.ApplicationPlugin;
import com.cu.sso.application.core.ApplicationPluginRegistry;
import com.cu.sso.application.core.DefaultApplicationPluginRegistry;
import com.cu.sso.application.core.model.ParsedAuthorizationRequest;
import com.cu.sso.application.core.model.ApplicationPluginInstanceView;
import com.cu.sso.application.core.model.ApplicationSessionView;
import com.cu.sso.application.core.model.CrossSiteRedirectDirective;
import com.cu.sso.permission.PermissionException;
import com.cu.sso.permission.PermissionSystemErrors;
import com.cu.sso.permission.PermissionSystemService;
import com.cu.sso.permission.PermissionSystemView;
import com.cu.sso.server.admin.application.schema.ApplicationPluginConfigSchemaCatalog;
import com.cu.sso.server.admin.pluginconfig.PluginConfigAttributesCodec;
import com.cu.sso.server.web.error.GlobalExceptionHandler;
import com.cu.sso.server.application.domain.ApplicationPluginInstanceBo;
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
                repository, registry, catalog, new PluginConfigAttributesCodec(MAPPER),
                new InMemoryPermissionSystemService());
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
        return createBody(instanceId, pluginId, instanceKey, enabled, defaultApplication, null, configValues);
    }

    static String createBody(String instanceId,
                             String pluginId,
                             String instanceKey,
                             Boolean enabled,
                             Boolean defaultApplication,
                             Long systemId,
                             Map<String, Object> configValues) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("applicationPluginInstanceId", instanceId);
        body.put("applicationPluginId", pluginId);
        body.put("applicationPluginInstanceKey", instanceKey);
        body.put("name", "Application " + instanceId);
        body.put("enabled", enabled);
        body.put("defaultApplication", defaultApplication);
        body.put("systemId", systemId);
        body.put("configValues", configValues);
        return MAPPER.writeValueAsString(body);
    }

    static String updateBody(String name, Map<String, Object> configValues) throws Exception {
        return updateBody(name, null, configValues);
    }

    static String updateBody(String name, Long systemId, Map<String, Object> configValues) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("systemId", systemId);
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
        public ParsedAuthorizationRequest parseAuthorizationRequest(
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

        private final Map<String, ApplicationPluginInstanceBo> byInstanceId = new LinkedHashMap<>();

        @Override
        public List<ApplicationPluginInstanceBo> findAllIncludingDisabled() {
            return byInstanceId.values().stream()
                    .sorted(Comparator.comparing(ApplicationPluginInstanceBo::getName)
                            .thenComparing(ApplicationPluginInstanceBo::getApplicationPluginInstanceId))
                    .toList();
        }

        @Override
        public Optional<ApplicationPluginInstanceBo> findByApplicationPluginInstanceIdIncludingDisabled(
                String applicationPluginInstanceId) {
            return Optional.ofNullable(byInstanceId.get(applicationPluginInstanceId));
        }

        @Override
        public Optional<ApplicationPluginInstanceBo> findByApplicationPluginInstanceId(
                String applicationPluginInstanceId) {
            return Optional.ofNullable(byInstanceId.get(applicationPluginInstanceId))
                    .filter(ApplicationPluginInstanceBo::isEnabled);
        }

        @Override
        public Optional<ApplicationPluginInstanceBo> findByApplicationPluginIdAndKey(
                String applicationPluginId, String applicationPluginInstanceKey) {
            return byInstanceId.values().stream()
                    .filter(ApplicationPluginInstanceBo::isEnabled)
                    .filter(instance -> instance.getApplicationPluginId().equals(applicationPluginId))
                    .filter(instance -> instance.getApplicationPluginInstanceKey().equals(applicationPluginInstanceKey))
                    .findFirst();
        }

        @Override
        public Optional<ApplicationPluginInstanceBo> findDefault() {
            return byInstanceId.values().stream()
                    .filter(ApplicationPluginInstanceBo::isEnabled)
                    .filter(ApplicationPluginInstanceBo::isDefault)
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
        public void insert(ApplicationPluginInstanceBo instance) {
            byInstanceId.put(instance.getApplicationPluginInstanceId(), instance);
        }

        @Override
        public void update(ApplicationPluginInstanceBo instance) {
            byInstanceId.put(instance.getApplicationPluginInstanceId(), instance);
        }

        @Override
        public void updateEnabled(String applicationPluginInstanceId, boolean enabled) {
            ApplicationPluginInstanceBo instance = byInstanceId.get(applicationPluginInstanceId);
            if (instance != null) {
                instance.setEnabled(enabled);
            }
        }

        @Override
        public long countBySystemId(long systemId) {
            return byInstanceId.values().stream()
                    .filter(instance -> instance.getSystemId() != null && instance.getSystemId() == systemId)
                    .count();
        }

        @Override
        public void updateSystemId(String applicationPluginInstanceId, Long systemId) {
            ApplicationPluginInstanceBo instance = byInstanceId.get(applicationPluginInstanceId);
            if (instance != null) {
                instance.setSystemId(systemId);
            }
        }

        @Override
        public void clearDefault() {
            byInstanceId.values().forEach(instance -> instance.setDefault(false));
        }

        @Override
        public void updateDefault(String applicationPluginInstanceId, boolean defaultApplication) {
            ApplicationPluginInstanceBo instance = byInstanceId.get(applicationPluginInstanceId);
            if (instance != null) {
                instance.setDefault(defaultApplication);
            }
        }

        @Override
        public void deleteByInstanceId(String applicationPluginInstanceId) {
            byInstanceId.remove(applicationPluginInstanceId);
        }

        List<ApplicationPluginInstanceBo> all() {
            return List.copyOf(byInstanceId.values());
        }
    }

    static final class InMemoryPermissionSystemService implements PermissionSystemService {

        private final Map<Long, PermissionSystemView> systems = new LinkedHashMap<>();

        InMemoryPermissionSystemService() {
            systems.put(1L, new PermissionSystemView(1L, "hr", "人力资源", null, false, true, 1, 1));
            systems.put(2L, new PermissionSystemView(2L, "identity-hub", "内置权限系统", null, true, true, 1, 1));
            systems.put(3L, new PermissionSystemView(3L, "disabled", "禁用系统", null, false, false, 1, 1));
        }

        @Override
        public List<PermissionSystemView> list() {
            return List.copyOf(systems.values());
        }

        @Override
        public PermissionSystemView get(long systemId) {
            PermissionSystemView system = systems.get(systemId);
            if (system == null) {
                throw new PermissionException(PermissionSystemErrors.PERMISSION_SYSTEM_NOT_FOUND,
                        "systemId", "systemId: NOT_FOUND");
            }
            return system;
        }

        @Override
        public PermissionSystemView create(com.cu.sso.permission.CreatePermissionSystemCommand command) {
            throw new UnsupportedOperationException();
        }

        @Override
        public PermissionSystemView update(long systemId,
                                           com.cu.sso.permission.UpdatePermissionSystemCommand command) {
            throw new UnsupportedOperationException();
        }

        @Override
        public PermissionSystemView setEnabled(long systemId, boolean enabled) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void delete(long systemId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public PermissionSystemView findBuiltin() {
            return systems.values().stream().filter(PermissionSystemView::builtin).findFirst()
                    .orElseThrow(() -> new IllegalStateException("built-in system missing"));
        }

        @Override
        public PermissionSystemView requireBindable(long systemId) {
            PermissionSystemView system = get(systemId);
            if (system.builtin()) {
                throw new PermissionException(PermissionSystemErrors.INVALID_PERMISSION_SYSTEM_BINDING,
                        "systemId", "systemId: BUILTIN_SYSTEM");
            }
            if (!system.enabled()) {
                throw new PermissionException(PermissionSystemErrors.PERMISSION_SYSTEM_DISABLED,
                        "systemId", "systemId: DISABLED");
            }
            return system;
        }

        @Override
        public boolean hasOwnReferences(long systemId) {
            return false;
        }
    }
}
