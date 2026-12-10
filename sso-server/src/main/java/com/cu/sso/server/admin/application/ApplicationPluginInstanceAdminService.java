package com.cu.sso.server.admin.application;

import com.cu.sso.application.core.ApplicationPlugin;
import com.cu.sso.application.core.ApplicationPluginRegistry;
import com.cu.sso.server.admin.application.dto.ApplicationPluginCatalogItemResp;
import com.cu.sso.server.admin.application.dto.ApplicationPluginInstanceDetailResp;
import com.cu.sso.server.admin.application.dto.ApplicationPluginInstanceSummaryResp;
import com.cu.sso.server.admin.application.dto.CreateApplicationPluginInstanceReq;
import com.cu.sso.server.admin.application.dto.UpdateApplicationPluginInstanceReq;
import com.cu.sso.server.admin.application.schema.ApplicationPluginConfigSchemaCatalog;
import com.cu.sso.server.admin.pluginconfig.PluginConfigAttributesCodec;
import com.cu.sso.server.admin.pluginconfig.PluginConfigSchema;
import com.cu.sso.server.admin.pluginconfig.PluginConfigSchemaDescriptor;
import com.cu.sso.server.error.BusinessException;
import com.cu.sso.permission.PermissionSystemService;
import com.cu.sso.server.application.domain.ApplicationPluginInstanceBo;
import com.cu.sso.server.application.repository.ApplicationPluginInstanceRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.node.ObjectNode;
import com.cu.sso.server.application.error.ApplicationInstanceErrors;
import com.cu.sso.server.error.CommonErrors;

/**
 * 应用插件实例管理服务：插件目录、实例 CRUD、启用/禁用、默认应用与 schema 驱动的配置校验。
 * 宿主只做通用结构校验，不解释 OAuth2/OIDC/SAML 等协议语义。
 * @author kewen
 * @since 2026-12-07
 */
@Service
public class ApplicationPluginInstanceAdminService {

    /** 实例业务 ID 用于管理路径与登录态，限制为 URL 安全的小写字符。 */
    private static final Pattern INSTANCE_ID_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9_-]{1,63}$");

    /** 实例键最大长度；OAuth2 client_id 与 SAML entityID 都能容纳。 */
    private static final int INSTANCE_KEY_MAX_LENGTH = 255;

    private final ApplicationPluginInstanceRepository instanceRepository;

    private final ApplicationPluginRegistry pluginRegistry;

    private final ApplicationPluginConfigSchemaCatalog schemaCatalog;

    private final PluginConfigAttributesCodec configCodec;

    private final PermissionSystemService permissionSystemService;

    public ApplicationPluginInstanceAdminService(ApplicationPluginInstanceRepository instanceRepository,
                                                 ApplicationPluginRegistry pluginRegistry,
                                                 ApplicationPluginConfigSchemaCatalog schemaCatalog,
                                                 PluginConfigAttributesCodec configCodec,
                                                 PermissionSystemService permissionSystemService) {
        this.instanceRepository = instanceRepository;
        this.pluginRegistry = pluginRegistry;
        this.schemaCatalog = schemaCatalog;
        this.configCodec = configCodec;
        this.permissionSystemService = permissionSystemService;
    }

    /** 返回当前进程已加载的应用插件目录及其 schema 状态。 */
    public List<ApplicationPluginCatalogItemResp> listPlugins() {
        return pluginRegistry.getAllPlugins().stream()
                .sorted(Comparator.comparing(ApplicationPlugin::displayName))
                .map(plugin -> {
                    PluginConfigSchemaDescriptor descriptor = schemaCatalog.find(plugin.applicationPluginId());
                    return new ApplicationPluginCatalogItemResp(
                            plugin.applicationPluginId(),
                            plugin.displayName(),
                            descriptor.status().name(),
                            descriptor.schema(),
                            descriptor.error());
                })
                .toList();
    }

    /** 管理列表包含禁用实例；不返回任何插件配置值。 */
    public List<ApplicationPluginInstanceSummaryResp> listInstances() {
        return instanceRepository.findAllIncludingDisabled().stream()
                .map(this::toSummary)
                .toList();
    }

    public ApplicationPluginInstanceDetailResp getInstance(String instanceId) {
        return toDetail(load(instanceId));
    }

    /**
     * 创建应用实例：校验宿主字段 → 确认插件已加载且 schema 可用 → 按 schema 校验配置
     * → 由仓储生成雪花主键落库 → 重新读取并返回字段级详情。
     *
     * @throws BusinessException 请求为空、字段非法、实例已存在或配置不符合 schema 时抛出
     */
    @Transactional
    public ApplicationPluginInstanceDetailResp create(CreateApplicationPluginInstanceReq request) {
        if (request == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "request body: REQUIRED");
        }

        String instanceId = requireInstanceId(request.applicationPluginInstanceId());
        String pluginId = requirePluginId(request.applicationPluginId());
        String instanceKey = requireInstanceKey(request.applicationPluginInstanceKey());
        String name = requireName(request.name());
        boolean enabled = request.enabled() == null || request.enabled();
        boolean defaultApplication = Boolean.TRUE.equals(request.defaultApplication());
        if (defaultApplication && !enabled) {
            throw new BusinessException(ApplicationInstanceErrors.APPLICATION_PLUGIN_INSTANCE_DISABLED,
                    "defaultApplication: INSTANCE_DISABLED");
        }

        if (instanceRepository.existsByApplicationPluginInstanceId(instanceId)) {
            throw new BusinessException(ApplicationInstanceErrors.APPLICATION_PLUGIN_INSTANCE_ALREADY_EXISTS,
                    "applicationPluginInstanceId: ALREADY_EXISTS");
        }
        if (instanceRepository.existsByApplicationPluginIdAndKey(pluginId, instanceKey)) {
            throw new BusinessException(ApplicationInstanceErrors.APPLICATION_PLUGIN_INSTANCE_ALREADY_EXISTS,
                    "applicationPluginInstanceKey: ALREADY_EXISTS");
        }

        PluginConfigSchema schema = requireSchema(pluginId);
        Map<String, Object> configValues = request.configValues() == null ? Map.of() : request.configValues();
        ObjectNode attributes = buildForCreate(schema, configValues);

        ApplicationPluginInstanceBo instance = new ApplicationPluginInstanceBo();
        instance.setApplicationPluginInstanceId(instanceId);
        instance.setApplicationPluginId(pluginId);
        instance.setApplicationPluginInstanceKey(instanceKey);
        instance.setName(name);
        instance.setEnabled(enabled);
        instance.setDefault(defaultApplication);
        instance.setApplicationPluginAttributes(configCodec.serialize(attributes));
        if (request.systemId() != null) {
            permissionSystemService.requireBindable(request.systemId());
            instance.setSystemId(request.systemId());
        }

        // 新默认应用必须先清除旧默认，避免部分唯一索引冲突。
        if (defaultApplication) {
            instanceRepository.clearDefault();
        }
        instanceRepository.insert(instance);

        return toDetail(load(instanceId));
    }

    /**
     * 修改应用实例：实例标识、插件标识和实例键不可变；启用状态和默认标记走独立端点。
     *
     * @throws BusinessException 请求为空、字段非法或配置不符合 schema 时抛出
     */
    @Transactional
    public ApplicationPluginInstanceDetailResp update(String instanceId,
                                                  UpdateApplicationPluginInstanceReq request) {
        if (request == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "request body: REQUIRED");
        }
        ApplicationPluginInstanceBo instance = load(instanceId);

        if (request.applicationPluginInstanceId() != null
                && !request.applicationPluginInstanceId().equals(instanceId)) {
            throw fieldError("applicationPluginInstanceId", "IMMUTABLE");
        }
        if (request.applicationPluginId() != null
                && !request.applicationPluginId().equals(instance.getApplicationPluginId())) {
            throw fieldError("applicationPluginId", "IMMUTABLE");
        }
        if (request.applicationPluginInstanceKey() != null
                && !request.applicationPluginInstanceKey().equals(instance.getApplicationPluginInstanceKey())) {
            throw fieldError("applicationPluginInstanceKey", "IMMUTABLE");
        }

        instance.setName(request.name() == null ? instance.getName() : requireName(request.name()));
        if (request.systemId() != null) {
            permissionSystemService.requireBindable(request.systemId());
            instance.setSystemId(request.systemId());
        }

        PluginConfigSchemaDescriptor descriptor = schemaCatalog.find(instance.getApplicationPluginId());
        Map<String, Object> configValues = request.configValues();
        if (descriptor.isAvailable()) {
            ObjectNode attributes = mergeForUpdate(
                    descriptor.schema(),
                    instance.getApplicationPluginAttributes(),
                    configValues == null ? Map.of() : configValues);
            instance.setApplicationPluginAttributes(configCodec.serialize(attributes));
        } else if (configValues != null && !configValues.isEmpty()) {
            throw fieldError("configValues", "SCHEMA_UNAVAILABLE");
        }

        instanceRepository.update(instance);
        return toDetail(load(instanceId));
    }

    /**
     * 只切换启用状态，避免把配置修改和启停混在同一次更新里。
     *
     * @throws BusinessException enabled 缺失或实例不存在时抛出
     */
    @Transactional
    public ApplicationPluginInstanceSummaryResp setEnabled(String instanceId, Boolean enabled) {
        if (enabled == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "enabled: REQUIRED");
        }
        ApplicationPluginInstanceBo instance = load(instanceId);
        instanceRepository.updateEnabled(instance.getApplicationPluginInstanceId(), enabled);
        instance.setEnabled(enabled);
        return toSummary(instance);
    }

    /**
     * 设置或清除默认应用。设置为默认时先清除旧默认；停用实例不能设为默认。
     *
     * @throws BusinessException defaultApplication 缺失、实例不存在或实例已停用时抛出
     */
    @Transactional
    public ApplicationPluginInstanceSummaryResp setDefault(String instanceId, Boolean defaultApplication) {
        if (defaultApplication == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "defaultApplication: REQUIRED");
        }
        ApplicationPluginInstanceBo instance = load(instanceId);
        if (defaultApplication) {
            if (!instance.isEnabled()) {
                throw new BusinessException(ApplicationInstanceErrors.APPLICATION_PLUGIN_INSTANCE_DISABLED,
                        "defaultApplication: INSTANCE_DISABLED");
            }
            instanceRepository.clearDefault();
        }
        instanceRepository.updateDefault(instance.getApplicationPluginInstanceId(), defaultApplication);
        instance.setDefault(defaultApplication);
        return toSummary(instance);
    }

    /**
     * 设置或清除应用实例的权限系统绑定。
     *
     * @param instanceId 实例业务标识
     * @param systemId   权限系统 ID；为空表示清除
     * @return 更新后的实例摘要
     * @throws BusinessException 实例不存在或权限系统不可绑定时抛出
     */
    @Transactional
    public ApplicationPluginInstanceSummaryResp setSystem(String instanceId, Long systemId) {
        ApplicationPluginInstanceBo instance = load(instanceId);
        if (systemId != null) {
            permissionSystemService.requireBindable(systemId);
        }
        instanceRepository.updateSystemId(instance.getApplicationPluginInstanceId(), systemId);
        instance.setSystemId(systemId);
        return toSummary(instance);
    }

    /** 永久删除实例；种子脚本由 seed_state 保护，不会在重启时复活。 */
    @Transactional
    public void delete(String instanceId) {
        ApplicationPluginInstanceBo instance = load(instanceId);
        instanceRepository.deleteByInstanceId(instance.getApplicationPluginInstanceId());
    }

    /** 懒加载实例；不存在统一映射为 APPLICATION_PLUGIN_INSTANCE_NOT_FOUND。 */
    private ApplicationPluginInstanceBo load(String instanceId) {
        return instanceRepository.findByApplicationPluginInstanceIdIncludingDisabled(instanceId)
                .orElseThrow(() -> new BusinessException(ApplicationInstanceErrors.APPLICATION_PLUGIN_INSTANCE_NOT_FOUND));
    }

    private ApplicationPluginInstanceSummaryResp toSummary(ApplicationPluginInstanceBo instance) {
        ApplicationPlugin plugin = pluginRegistry
                .findByApplicationPluginId(instance.getApplicationPluginId())
                .orElse(null);
        return new ApplicationPluginInstanceSummaryResp(
                instance.getApplicationPluginInstanceId(),
                instance.getApplicationPluginId(),
                instance.getApplicationPluginInstanceKey(),
                instance.getName(),
                plugin == null ? null : plugin.displayName(),
                plugin != null,
                instance.isEnabled(),
                instance.isDefault(),
                instance.getSystemId());
    }

    private ApplicationPluginInstanceDetailResp toDetail(ApplicationPluginInstanceBo instance) {
        ApplicationPlugin plugin = pluginRegistry
                .findByApplicationPluginId(instance.getApplicationPluginId())
                .orElse(null);
        PluginConfigSchemaDescriptor descriptor = schemaCatalog.find(instance.getApplicationPluginId());
        Map<String, Object> configValues = Map.of();
        Map<String, Boolean> secretStates = Map.of();

        if (descriptor.isAvailable()) {
            try {
                configValues = configCodec.visibleValues(
                        descriptor.schema(), instance.getApplicationPluginAttributes());
                secretStates = configCodec.secretStates(
                        descriptor.schema(), instance.getApplicationPluginAttributes());
            } catch (IllegalArgumentException e) {
                throw new BusinessException(ApplicationInstanceErrors.INVALID_APPLICATION_PLUGIN_INSTANCE_CONFIG, e.getMessage());
            }
        }

        return new ApplicationPluginInstanceDetailResp(
                instance.getApplicationPluginInstanceId(),
                instance.getApplicationPluginId(),
                instance.getApplicationPluginInstanceKey(),
                instance.getName(),
                plugin == null ? null : plugin.displayName(),
                plugin != null,
                instance.isEnabled(),
                instance.isDefault(),
                instance.getSystemId(),
                configValues,
                secretStates);
    }

    private ObjectNode buildForCreate(PluginConfigSchema schema, Map<String, Object> configValues) {
        try {
            return configCodec.buildForCreate(schema, configValues,
                    ApplicationInstanceErrors.INVALID_APPLICATION_PLUGIN_INSTANCE_CONFIG);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ApplicationInstanceErrors.INVALID_APPLICATION_PLUGIN_INSTANCE_CONFIG, e.getMessage());
        } catch (IllegalStateException e) {
            throw new BusinessException(CommonErrors.INTERNAL_ERROR, e.getMessage());
        }
    }

    private ObjectNode mergeForUpdate(PluginConfigSchema schema,
                                      String existingAttributes,
                                      Map<String, Object> configValues) {
        try {
            return configCodec.mergeForUpdate(schema, existingAttributes, configValues,
                    ApplicationInstanceErrors.INVALID_APPLICATION_PLUGIN_INSTANCE_CONFIG);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ApplicationInstanceErrors.INVALID_APPLICATION_PLUGIN_INSTANCE_CONFIG, e.getMessage());
        } catch (IllegalStateException e) {
            throw new BusinessException(CommonErrors.INTERNAL_ERROR, e.getMessage());
        }
    }

    private PluginConfigSchema requireSchema(String pluginId) {
        PluginConfigSchemaDescriptor descriptor = schemaCatalog.find(pluginId);
        if (!descriptor.isAvailable()) {
            throw fieldError("configValues", "SCHEMA_UNAVAILABLE");
        }
        return descriptor.schema();
    }

    private String requireInstanceId(String instanceId) {
        if (instanceId == null || !INSTANCE_ID_PATTERN.matcher(instanceId).matches()) {
            throw new BusinessException(ApplicationInstanceErrors.INVALID_APPLICATION_PLUGIN_INSTANCE_ID,
                    "applicationPluginInstanceId: INVALID");
        }
        return instanceId;
    }

    private String requirePluginId(String pluginId) {
        if (pluginId == null || pluginId.isBlank()) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "applicationPluginId: REQUIRED");
        }
        if (pluginRegistry.findByApplicationPluginId(pluginId).isEmpty()) {
            throw new BusinessException(ApplicationInstanceErrors.APPLICATION_PLUGIN_NOT_FOUND,
                    "applicationPluginId: PLUGIN_NOT_LOADED");
        }
        return pluginId;
    }

    private String requireInstanceKey(String instanceKey) {
        if (instanceKey == null || instanceKey.isBlank()) {
            throw fieldError("applicationPluginInstanceKey", "REQUIRED");
        }
        String trimmed = instanceKey.trim();
        if (trimmed.length() > INSTANCE_KEY_MAX_LENGTH) {
            throw fieldError("applicationPluginInstanceKey", "TOO_LONG");
        }
        return trimmed;
    }

    private String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw fieldError("name", "REQUIRED");
        }
        return name;
    }

    private BusinessException fieldError(String field, String error) {
        return new BusinessException(ApplicationInstanceErrors.INVALID_APPLICATION_PLUGIN_INSTANCE_CONFIG,
                field + ": " + error);
    }
}
