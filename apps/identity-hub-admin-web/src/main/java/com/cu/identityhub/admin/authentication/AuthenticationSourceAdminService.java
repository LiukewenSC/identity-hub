package com.cu.identityhub.admin.authentication;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.host.authentication.AuthenticationSourceManagementService;
import com.cu.identityhub.host.authentication.CreateAuthenticationSourceCommand;
import com.cu.identityhub.host.authentication.UpdateAuthenticationSourceCommand;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.host.authentication.error.AuthenticationSourceErrors;
import com.cu.identityhub.plugin.authentication.core.AuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.PluginRegistry;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import com.cu.identityhub.admin.authentication.dto.AuthenticationSourceDetailResp;
import com.cu.identityhub.admin.authentication.dto.AuthenticationSourceSummaryResp;
import com.cu.identityhub.admin.authentication.dto.CreateAuthenticationSourceReq;
import com.cu.identityhub.admin.authentication.dto.PluginCatalogItemResp;
import com.cu.identityhub.admin.authentication.dto.UpdateAuthenticationSourceReq;
import com.cu.identityhub.admin.authentication.schema.PluginConfigSchemaCatalog;
import com.cu.identityhub.admin.pluginconfig.PluginConfigAttributesCodec;
import com.cu.identityhub.admin.pluginconfig.PluginConfigSchema;
import com.cu.identityhub.admin.pluginconfig.PluginConfigSchemaDescriptor;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.node.ObjectNode;

/**
 * 认证源管理服务：插件目录、schema 驱动的配置校验与 Resp 映射。
 * 实例业务规则（唯一性、不可变、用户映射白名单）由认证域管理服务承载，
 * 本类只做宿主字段格式校验、插件加载/schema 校验与 HTTP 边界映射。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Service
public class AuthenticationSourceAdminService {

    /** 认证源配置读写诊断日志；只记录异常类型，不记录配置值。 */
    private static final Logger log = LoggerFactory.getLogger(AuthenticationSourceAdminService.class);

    /** 实例业务 ID 会进入公开回调路径，限制为 URL 安全的小写字符。 */
    private static final Pattern INSTANCE_ID_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9_-]{1,63}$");

    /** 宿主持有的本地账号映射白名单；工号是稳定对外身份键。 */
    private static final Set<String> USER_FIELD_MAPPINGS = Set.of("employeeNo", "username", "email", "phone");

    /** 认证源管理服务（域规则承载方）。 */
    private final AuthenticationSourceManagementService managementService;

    /** 认证插件注册表。 */
    private final PluginRegistry pluginRegistry;

    /** 插件配置 schema 目录。 */
    private final PluginConfigSchemaCatalog schemaCatalog;

    /** 插件配置编解码器。 */
    private final PluginConfigAttributesCodec configCodec;

    public AuthenticationSourceAdminService(AuthenticationSourceManagementService managementService,
                                            PluginRegistry pluginRegistry,
                                            PluginConfigSchemaCatalog schemaCatalog,
                                            PluginConfigAttributesCodec configCodec) {
        this.managementService = managementService;
        this.pluginRegistry = pluginRegistry;
        this.schemaCatalog = schemaCatalog;
        this.configCodec = configCodec;
    }

    /**
     * 返回当前进程已加载的插件目录，并附带各自的 schema 加载状态。
     * 这里只做展示层排序；插件对第一步/第二步的支持由插件自身声明，管理面不解释。
     */
    public List<PluginCatalogItemResp> listPlugins() {
        return pluginRegistry.getAllPlugins().stream()
                .sorted(Comparator.comparing(AuthenticationPlugin::displayName))
                .map(plugin -> {
                    PluginConfigSchemaDescriptor descriptor = schemaCatalog.find(plugin.authenticationPluginId());
                    return new PluginCatalogItemResp(
                            plugin.authenticationPluginId(),
                            plugin.displayName(),
                            plugin.authType().name(),
                            plugin.supportFirstAuth(),
                            plugin.supportSecondAuth(),
                            descriptor.status().name(),
                            descriptor.schema(),
                            descriptor.error());
                })
                .toList();
    }

    /**
     * 管理列表包含已禁用实例；公开登录列表走域查询服务的启用列表，两者不能混用。
     */
    public List<AuthenticationSourceSummaryResp> listSources() {
        return managementService.listAllIncludingDisabled().stream()
                .map(this::toSummary)
                .toList();
    }

    public AuthenticationSourceDetailResp getSource(String instanceId) {
        return toDetail(load(instanceId));
    }

    /**
     * 创建认证源实例：校验宿主字段与插件 schema，再委托域管理服务落库。
     *
     * @throws BusinessException 字段非法、实例已存在或插件配置校验失败时抛出
     */
    @Transactional
    public AuthenticationSourceDetailResp create(CreateAuthenticationSourceReq request) {
        if (request == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "request body: REQUIRED");
        }

        String instanceId = requireInstanceId(request.authenticationPluginInstanceId());
        String pluginId = requirePluginId(request.authenticationPluginId());
        String name = requireName(request.name());
        int securityLevel = request.securityLevel() == null ? 5 : requireSecurityLevel(request.securityLevel());
        int displayOrder = request.displayOrder() == null ? 0 : request.displayOrder();
        boolean enabled = request.enabled() == null || request.enabled();
        String userFieldMapping = normalizeUserFieldMapping(request.userFieldMapping());

        // 只允许创建带可用 schema 的插件实例；配置值完全由 schema 驱动，不做协议特判。
        PluginConfigSchema schema = requireSchema(pluginId);
        Map<String, Object> configValues = request.configValues() == null ? Map.of() : request.configValues();
        ObjectNode attributes = buildForCreate(schema, configValues);

        AuthenticationPluginInstanceBo created = managementService.create(new CreateAuthenticationSourceCommand(
                instanceId, pluginId, name, securityLevel, displayOrder, enabled,
                userFieldMapping, configCodec.serialize(attributes)));
        return toDetail(created);
    }

    /**
     * 修改认证源实例：schema 合并在本层，不可变校验与落库委托域管理服务。
     *
     * @throws BusinessException 实例不存在、身份字段被修改或配置校验失败时抛出
     */
    @Transactional
    public AuthenticationSourceDetailResp update(String instanceId, UpdateAuthenticationSourceReq request) {
        if (request == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "request body: REQUIRED");
        }
        AuthenticationPluginInstanceBo instance = load(instanceId);

        // 身份字段不可变须在 schema 合并之前拒绝，与收口前错误优先级保持一致（域服务仍会复核）。
        if (request.authenticationPluginInstanceId() != null
                && !request.authenticationPluginInstanceId().equals(instanceId)) {
            throw fieldError("authenticationPluginInstanceId", "IMMUTABLE");
        }
        if (request.authenticationPluginId() != null
                && !request.authenticationPluginId().equals(instance.getAuthenticationPluginId())) {
            throw fieldError("authenticationPluginId", "IMMUTABLE");
        }

        PluginConfigSchemaDescriptor descriptor = schemaCatalog.find(instance.getAuthenticationPluginId());
        Map<String, Object> configValues = request.configValues();
        String attributes = null;
        if (descriptor.isAvailable()) {
            ObjectNode merged = mergeForUpdate(
                    descriptor.schema(),
                    instance.getAuthPluginAttributes(),
                    configValues == null ? Map.of() : configValues);
            attributes = configCodec.serialize(merged);
        } else if (configValues != null && !configValues.isEmpty()) {
            // schema 不可用时禁止改插件配置，但允许继续修改名称、排序等宿主字段。
            throw fieldError("configValues", "SCHEMA_UNAVAILABLE");
        }

        AuthenticationPluginInstanceBo updated = managementService.update(instanceId,
                new UpdateAuthenticationSourceCommand(
                        request.authenticationPluginInstanceId(),
                        request.authenticationPluginId(),
                        request.name(),
                        request.securityLevel(),
                        request.displayOrder(),
                        request.userFieldMapping(),
                        attributes));
        return toDetail(updated);
    }

    /**
     * 只切换启用状态，避免把配置修改和启停混在同一次更新里。
     *
     * @throws BusinessException enabled 缺失或实例不存在时抛出
     */
    @Transactional
    public AuthenticationSourceSummaryResp setEnabled(String instanceId, Boolean enabled) {
        if (enabled == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "enabled: REQUIRED");
        }
        return toSummary(managementService.setEnabled(instanceId, enabled));
    }

    /**
     * 永久删除实例；种子脚本由 seed_state 保护，不会在重启时复活已删除的种子实例。
     */
    @Transactional
    public void delete(String instanceId) {
        managementService.delete(instanceId);
    }

    /** 懒加载实例；不存在统一映射为 AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND。 */
    private AuthenticationPluginInstanceBo load(String instanceId) {
        return managementService.findByIdIncludingDisabled(instanceId)
                .orElseThrow(() -> new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND));
    }

    /** 列表摘要不包含任何配置值，只暴露宿主字段和插件展示信息。 */
    private AuthenticationSourceSummaryResp toSummary(AuthenticationPluginInstanceBo instance) {
        AuthenticationPlugin plugin = pluginRegistry
                .findByAuthenticationPluginId(instance.getAuthenticationPluginId())
                .orElse(null);
        return new AuthenticationSourceSummaryResp(
                instance.getAuthenticationPluginInstanceId(),
                instance.getAuthenticationPluginId(),
                instance.getName(),
                plugin == null ? null : plugin.displayName(),
                plugin == null ? null : plugin.authType().name(),
                plugin != null,
                instance.isEnabled(),
                instance.getSecurityLevel(),
                instance.getDisplayOrder(),
                instance.getUserFieldMapping());
    }

    private AuthenticationSourceDetailResp toDetail(AuthenticationPluginInstanceBo instance) {
        AuthenticationPlugin plugin = pluginRegistry
                .findByAuthenticationPluginId(instance.getAuthenticationPluginId())
                .orElse(null);
        PluginConfigSchemaDescriptor descriptor = schemaCatalog.find(instance.getAuthenticationPluginId());
        Map<String, Object> configValues = Map.of();
        Map<String, Boolean> secretStates = Map.of();

        // 只暴露 schema 声明的字段：非密钥返回值，密钥只返回 configured 状态。
        // 未声明的历史 key 继续留在存储里，但不出现在详情响应中。
        if (descriptor.isAvailable()) {
            try {
                configValues = configCodec.visibleValues(descriptor.schema(), instance.getAuthPluginAttributes());
                secretStates = configCodec.secretStates(descriptor.schema(), instance.getAuthPluginAttributes());
            } catch (IllegalArgumentException e) {
                log.warn("Stored authentication source config is invalid: exception={}",
                        e.getClass().getSimpleName());
                throw new BusinessException(AuthenticationPluginErrors.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG, e.getMessage());
            }
        }

        return new AuthenticationSourceDetailResp(
                instance.getAuthenticationPluginInstanceId(),
                instance.getAuthenticationPluginId(),
                instance.getName(),
                plugin == null ? null : plugin.displayName(),
                plugin == null ? null : plugin.authType().name(),
                plugin != null,
                instance.isEnabled(),
                instance.getSecurityLevel(),
                instance.getDisplayOrder(),
                instance.getUserFieldMapping(),
                configValues,
                secretStates);
    }

    /** 把共享 codec 的字段级异常映射为认证源配置错误码。 */
    private ObjectNode buildForCreate(PluginConfigSchema schema, Map<String, Object> configValues) {
        try {
            return configCodec.buildForCreate(schema, configValues,
                    AuthenticationPluginErrors.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(AuthenticationPluginErrors.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG, e.getMessage());
        } catch (IllegalStateException e) {
            log.error("Authentication source config serialization failed: exception={}",
                    e.getClass().getSimpleName());
            throw new BusinessException(CommonErrors.INTERNAL_ERROR, e.getMessage());
        }
    }

    /** 把共享 codec 的更新合并异常映射为认证源配置错误码。 */
    private ObjectNode mergeForUpdate(PluginConfigSchema schema,
                                      String existingAttributes,
                                      Map<String, Object> configValues) {
        try {
            return configCodec.mergeForUpdate(schema, existingAttributes, configValues,
                    AuthenticationPluginErrors.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(AuthenticationPluginErrors.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG, e.getMessage());
        } catch (IllegalStateException e) {
            log.error("Authentication source config merge failed: exception={}",
                    e.getClass().getSimpleName());
            throw new BusinessException(CommonErrors.INTERNAL_ERROR, e.getMessage());
        }
    }

    /** 创建和改配置都要求插件 schema 可用；schema 缺失/非法时管理面只允许宿主字段操作。 */
    private PluginConfigSchema requireSchema(String pluginId) {
        PluginConfigSchemaDescriptor descriptor = schemaCatalog.find(pluginId);
        if (!descriptor.isAvailable()) {
            throw fieldError("configValues", "SCHEMA_UNAVAILABLE");
        }
        return descriptor.schema();
    }

    /** 实例业务 ID 会进入公开回调路径，必须是 URL 安全且稳定的。 */
    private String requireInstanceId(String instanceId) {
        if (instanceId == null || !INSTANCE_ID_PATTERN.matcher(instanceId).matches()) {
            throw new BusinessException(AuthenticationSourceErrors.INVALID_AUTHENTICATION_SOURCE_ID,
                    "authenticationPluginInstanceId: INVALID");
        }
        return instanceId;
    }

    /** 插件必须当前已加载；未加载的插件不能新建实例。 */
    private String requirePluginId(String pluginId) {
        if (pluginId == null || pluginId.isBlank()) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "authenticationPluginId: REQUIRED");
        }
        if (pluginRegistry.findByAuthenticationPluginId(pluginId).isEmpty()) {
            throw new BusinessException(AuthenticationSourceErrors.PLUGIN_NOT_FOUND, "authenticationPluginId: PLUGIN_NOT_LOADED");
        }
        return pluginId;
    }

    /** 名称必填；这里只做空白校验，长度和展示规则由前端/产品决定。 */
    private String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw fieldError("name", "REQUIRED");
        }
        return name;
    }

    /** 安全等级当前只要求非负，具体业务语义后续再收敛。 */
    private int requireSecurityLevel(int securityLevel) {
        if (securityLevel < 0) {
            throw fieldError("securityLevel", "MUST_BE_NON_NEGATIVE");
        }
        return securityLevel;
    }

    /** 用户映射字段必须落在宿主的本地账号查询白名单内。 */
    private String normalizeUserFieldMapping(String mapping) {
        String normalized = mapping == null || mapping.isBlank() ? "username" : mapping;
        if (!USER_FIELD_MAPPINGS.contains(normalized)) {
            throw fieldError("userFieldMapping", "UNSUPPORTED");
        }
        return normalized;
    }

    /** 字段级错误只携带字段 key 与错误类型，绝不回显提交值。 */
    private BusinessException fieldError(String field, String error) {
        return new BusinessException(AuthenticationPluginErrors.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG,
                field + ": " + error);
    }
}
