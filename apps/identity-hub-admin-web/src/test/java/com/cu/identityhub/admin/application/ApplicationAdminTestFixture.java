package com.cu.identityhub.admin.application;

import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import com.cu.identityhub.plugin.application.core.DefaultApplicationPluginRegistry;
import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationSessionView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSystemErrors;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.admin.application.schema.ApplicationPluginConfigSchemaCatalog;
import com.cu.identityhub.admin.pluginconfig.PluginConfigAttributesCodec;
import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.application.ApplicationInstanceManagementService;
import com.cu.identityhub.host.application.CreateApplicationInstanceCommand;
import com.cu.identityhub.host.application.UpdateApplicationInstanceCommand;
import com.cu.identityhub.host.application.domain.SystemApplicationConstant;
import com.cu.identityhub.host.application.error.ApplicationInstanceErrors;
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

    static ApplicationPluginInstanceAdminService service(InMemoryApplicationInstanceManagementService management,
                                                         ApplicationPluginRegistry registry) {
        ApplicationPluginConfigSchemaCatalog catalog = new ApplicationPluginConfigSchemaCatalog(registry, MAPPER);
        return new ApplicationPluginInstanceAdminService(
                management, registry, catalog, new PluginConfigAttributesCodec(MAPPER),
                org.mockito.Mockito.mock(com.cu.identityhub.host.file.FileStorageService.class));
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

    /**
     * 管理服务内存替身：仅模拟存储与契约级拒绝（存在性/不可变/系统保护/绑定校验），
     * 域规则的真实实现由 application-impl 的单元测试覆盖。
     */
    static final class InMemoryApplicationInstanceManagementService
            implements ApplicationInstanceManagementService {

        private final Map<String, ApplicationPluginInstanceBo> byInstanceId = new LinkedHashMap<>();
        private final InMemoryPermissionSystemService permissionSystems = new InMemoryPermissionSystemService();
        private long nextId = 1L;

        @Override
        public List<ApplicationPluginInstanceBo> listAllIncludingDisabled() {
            return byInstanceId.values().stream()
                    .sorted(Comparator.comparing(ApplicationPluginInstanceBo::getName)
                            .thenComparing(ApplicationPluginInstanceBo::getApplicationPluginInstanceId))
                    .toList();
        }

        @Override
        public Optional<ApplicationPluginInstanceBo> findByIdIncludingDisabled(String applicationPluginInstanceId) {
            return Optional.ofNullable(byInstanceId.get(applicationPluginInstanceId));
        }

        @Override
        public ApplicationPluginInstanceBo create(CreateApplicationInstanceCommand command) {
            if (byInstanceId.containsKey(command.applicationPluginInstanceId())) {
                throw new BusinessException(ApplicationInstanceErrors.APPLICATION_PLUGIN_INSTANCE_ALREADY_EXISTS,
                        "applicationPluginInstanceId: ALREADY_EXISTS");
            }
            boolean keyExists = byInstanceId.values().stream().anyMatch(i ->
                    i.getApplicationPluginId().equals(command.applicationPluginId())
                            && i.getApplicationPluginInstanceKey().equals(command.applicationPluginInstanceKey()));
            if (keyExists) {
                throw new BusinessException(ApplicationInstanceErrors.APPLICATION_PLUGIN_INSTANCE_ALREADY_EXISTS,
                        "applicationPluginInstanceKey: ALREADY_EXISTS");
            }
            if (command.systemId() != null) {
                permissionSystems.requireBindable(command.systemId());
            }
            ApplicationPluginInstanceBo instance = new ApplicationPluginInstanceBo();
            instance.setId(nextId++);
            instance.setApplicationPluginInstanceId(command.applicationPluginInstanceId());
            instance.setApplicationPluginId(command.applicationPluginId());
            instance.setApplicationPluginInstanceKey(command.applicationPluginInstanceKey());
            instance.setName(command.name());
            instance.setEnabled(command.enabled());
            instance.setApplicationPluginAttributes(command.applicationPluginAttributes());
            instance.setSystemId(command.systemId());
            instance.setIconFileId(command.iconFileId());
            byInstanceId.put(instance.getApplicationPluginInstanceId(), instance);
            return instance;
        }

        @Override
        public ApplicationPluginInstanceBo update(String applicationPluginInstanceId,
                                                  UpdateApplicationInstanceCommand command) {
            ApplicationPluginInstanceBo instance = load(applicationPluginInstanceId);
            if (SystemApplicationConstant.isSystem(instance.getApplicationPluginInstanceId())) {
                throw new BusinessException(ApplicationInstanceErrors.SYSTEM_APPLICATION_PROTECTED,
                        "applicationPluginInstanceId: SYSTEM_PROTECTED");
            }
            if (command.requestedApplicationPluginInstanceId() != null
                    && !command.requestedApplicationPluginInstanceId().equals(applicationPluginInstanceId)) {
                throw immutable("applicationPluginInstanceId");
            }
            if (command.requestedApplicationPluginId() != null
                    && !command.requestedApplicationPluginId().equals(instance.getApplicationPluginId())) {
                throw immutable("applicationPluginId");
            }
            if (command.requestedApplicationPluginInstanceKey() != null
                    && !command.requestedApplicationPluginInstanceKey()
                            .equals(instance.getApplicationPluginInstanceKey())) {
                throw immutable("applicationPluginInstanceKey");
            }
            if (command.name() != null) {
                instance.setName(command.name());
            }
            if (command.systemId() != null) {
                permissionSystems.requireBindable(command.systemId());
                instance.setSystemId(command.systemId());
            }
            if (command.applicationPluginAttributes() != null) {
                instance.setApplicationPluginAttributes(command.applicationPluginAttributes());
            }
            return instance;
        }

        @Override
        public ApplicationPluginInstanceBo setEnabled(String applicationPluginInstanceId, boolean enabled) {
            ApplicationPluginInstanceBo instance = load(applicationPluginInstanceId);
            if (SystemApplicationConstant.isSystem(instance.getApplicationPluginInstanceId()) && !enabled) {
                throw new BusinessException(ApplicationInstanceErrors.SYSTEM_APPLICATION_PROTECTED,
                        "applicationPluginInstanceId: SYSTEM_PROTECTED");
            }
            instance.setEnabled(enabled);
            return instance;
        }

        @Override
        public ApplicationPluginInstanceBo setSystemId(String applicationPluginInstanceId, Long systemId) {
            ApplicationPluginInstanceBo instance = load(applicationPluginInstanceId);
            if (SystemApplicationConstant.isSystem(instance.getApplicationPluginInstanceId())) {
                throw new BusinessException(ApplicationInstanceErrors.SYSTEM_APPLICATION_PROTECTED,
                        "applicationPluginInstanceId: SYSTEM_PROTECTED");
            }
            if (systemId != null) {
                permissionSystems.requireBindable(systemId);
            }
            instance.setSystemId(systemId);
            return instance;
        }

        @Override
        public ApplicationPluginInstanceBo setIconFileId(String applicationPluginInstanceId, Long iconFileId) {
            ApplicationPluginInstanceBo instance = load(applicationPluginInstanceId);
            if (SystemApplicationConstant.isSystem(instance.getApplicationPluginInstanceId())) {
                throw new BusinessException(ApplicationInstanceErrors.SYSTEM_APPLICATION_PROTECTED,
                        "applicationPluginInstanceId: SYSTEM_PROTECTED");
            }
            instance.setIconFileId(iconFileId);
            return instance;
        }

        @Override
        public void delete(String applicationPluginInstanceId) {
            ApplicationPluginInstanceBo instance = load(applicationPluginInstanceId);
            if (SystemApplicationConstant.isSystem(instance.getApplicationPluginInstanceId())) {
                throw new BusinessException(ApplicationInstanceErrors.SYSTEM_APPLICATION_PROTECTED,
                        "applicationPluginInstanceId: SYSTEM_PROTECTED");
            }
            byInstanceId.remove(applicationPluginInstanceId);
        }

        @Override
        public long countBySystemId(long systemId) {
            return byInstanceId.values().stream()
                    .filter(instance -> instance.getSystemId() != null && instance.getSystemId() == systemId)
                    .count();
        }

        Optional<ApplicationPluginInstanceBo> findByApplicationPluginInstanceIdIncludingDisabled(
                String applicationPluginInstanceId) {
            return Optional.ofNullable(byInstanceId.get(applicationPluginInstanceId));
        }

        Optional<ApplicationPluginInstanceBo> findByApplicationPluginInstanceId(
                String applicationPluginInstanceId) {
            return Optional.ofNullable(byInstanceId.get(applicationPluginInstanceId))
                    .filter(ApplicationPluginInstanceBo::isEnabled);
        }

        Optional<ApplicationPluginInstanceBo> findByApplicationPluginIdAndKey(
                String applicationPluginId, String applicationPluginInstanceKey) {
            return byInstanceId.values().stream()
                    .filter(ApplicationPluginInstanceBo::isEnabled)
                    .filter(instance -> instance.getApplicationPluginId().equals(applicationPluginId))
                    .filter(instance -> instance.getApplicationPluginInstanceKey().equals(applicationPluginInstanceKey))
                    .findFirst();
        }

        List<ApplicationPluginInstanceBo> all() {
            return List.copyOf(byInstanceId.values());
        }

        private ApplicationPluginInstanceBo load(String applicationPluginInstanceId) {
            ApplicationPluginInstanceBo instance = byInstanceId.get(applicationPluginInstanceId);
            if (instance == null) {
                throw new BusinessException(ApplicationInstanceErrors.APPLICATION_PLUGIN_INSTANCE_NOT_FOUND);
            }
            return instance;
        }

        private BusinessException immutable(String field) {
            return new BusinessException(ApplicationInstanceErrors.INVALID_APPLICATION_PLUGIN_INSTANCE_CONFIG,
                    field + ": IMMUTABLE");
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
        public PermissionSystemView create(com.cu.identityhub.host.permission.CreatePermissionSystemCommand command) {
            throw new UnsupportedOperationException();
        }

        @Override
        public PermissionSystemView update(long systemId,
                                           com.cu.identityhub.host.permission.UpdatePermissionSystemCommand command) {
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
