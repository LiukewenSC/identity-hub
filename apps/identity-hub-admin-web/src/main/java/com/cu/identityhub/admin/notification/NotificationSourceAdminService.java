package com.cu.identityhub.admin.notification;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.host.notification.CreateNotificationInstanceCommand;
import com.cu.identityhub.host.notification.NotificationInstanceManagementService;
import com.cu.identityhub.host.notification.NotificationSettingService;
import com.cu.identityhub.host.notification.UpdateNotificationInstanceCommand;
import com.cu.identityhub.host.notification.domain.NotificationPluginInstanceBo;
import com.cu.identityhub.host.notification.error.NotificationSourceErrors;
import com.cu.identityhub.host.notification.service.NotificationSendResult;
import com.cu.identityhub.host.notification.service.NotificationService;
import com.cu.identityhub.plugin.notification.core.NotificationPlugin;
import com.cu.identityhub.plugin.notification.core.NotificationPluginRegistry;
import com.cu.identityhub.plugin.notification.core.SystemNotificationPlugin;
import com.cu.identityhub.plugin.notification.core.UserNotificationPlugin;
import com.cu.identityhub.plugin.notification.core.model.NotificationCategory;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginErrors;
import com.cu.identityhub.plugin.notification.core.model.SystemNotificationMessage;
import com.cu.identityhub.plugin.notification.core.model.UserNotificationMessage;
import com.cu.identityhub.admin.notification.dto.CreateNotificationSourceReq;
import com.cu.identityhub.admin.notification.dto.NotificationPluginCatalogItemResp;
import com.cu.identityhub.admin.notification.dto.NotificationSendResp;
import com.cu.identityhub.admin.notification.dto.NotificationSettingsResp;
import com.cu.identityhub.admin.notification.dto.NotificationSourceDetailResp;
import com.cu.identityhub.admin.notification.dto.NotificationSourceSummaryResp;
import com.cu.identityhub.admin.notification.dto.SetDefaultSystemNotificationPluginReq;
import com.cu.identityhub.admin.notification.dto.SetDefaultUserNotificationPluginReq;
import com.cu.identityhub.admin.notification.dto.TestNotificationReq;
import com.cu.identityhub.admin.notification.dto.UpdateNotificationSourceReq;
import com.cu.identityhub.admin.notification.schema.NotificationPluginConfigSchemaCatalog;
import com.cu.identityhub.admin.pluginconfig.PluginConfigAttributesCodec;
import com.cu.identityhub.admin.pluginconfig.PluginConfigSchema;
import com.cu.identityhub.admin.pluginconfig.PluginConfigSchemaDescriptor;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.node.ObjectNode;

/**
 * 通知源管理服务：插件目录、schema 校验、Resp 映射与测试发送分发。
 * 实例规则（单启用、不可变）与全局设置校验由通知域服务承载，本类只做
 * 宿主字段格式校验、插件加载/schema 校验与 HTTP 边界映射。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Service
public class NotificationSourceAdminService {

    /** 通知源配置读写诊断日志；只记录异常类型，不记录配置值或收件人。 */
    private static final Logger log = LoggerFactory.getLogger(NotificationSourceAdminService.class);

    /** 实例业务标识会进入管理 API 路径，限制为 URL 安全的小写字符。 */
    private static final Pattern INSTANCE_ID_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9_-]{1,63}$");

    /** 通知源实例管理服务（域规则承载方）。 */
    private final NotificationInstanceManagementService managementService;

    /** 通知全局设置服务。 */
    private final NotificationSettingService settingService;

    /** 通知插件注册表。 */
    private final NotificationPluginRegistry pluginRegistry;

    /** 插件配置 schema 目录。 */
    private final NotificationPluginConfigSchemaCatalog schemaCatalog;

    /** 插件配置编解码器。 */
    private final PluginConfigAttributesCodec configCodec;

    /** 通知发送服务（测试发送）。 */
    private final NotificationService notificationService;

    public NotificationSourceAdminService(NotificationInstanceManagementService managementService,
                                          NotificationSettingService settingService,
                                          NotificationPluginRegistry pluginRegistry,
                                          NotificationPluginConfigSchemaCatalog schemaCatalog,
                                          PluginConfigAttributesCodec configCodec,
                                          NotificationService notificationService) {
        this.managementService = managementService;
        this.settingService = settingService;
        this.pluginRegistry = pluginRegistry;
        this.schemaCatalog = schemaCatalog;
        this.configCodec = configCodec;
        this.notificationService = notificationService;
    }

    /**
     * 返回当前进程已加载的通知插件目录，附带 schema 状态、启用实例和默认标记。
     *
     * @return 插件目录
     */
    public List<NotificationPluginCatalogItemResp> listPlugins() {
        var settings = settingService.getSettings();
        return pluginRegistry.getAllPlugins().stream()
                .sorted(Comparator.comparing(NotificationPlugin::displayName))
                .map(plugin -> {
                    PluginConfigSchemaDescriptor descriptor = schemaCatalog.find(plugin.notificationPluginId());
                    NotificationPluginInstanceBo enabled = managementService
                            .findEnabledByPluginId(plugin.notificationPluginId())
                            .orElse(null);
                    return new NotificationPluginCatalogItemResp(
                            plugin.notificationPluginId(),
                            plugin.displayName(),
                            supportedCategories(plugin),
                            requiresSystemRecipient(plugin),
                            descriptor.status().name(),
                            descriptor.schema(),
                            descriptor.error(),
                            enabled == null ? null : enabled.getNotificationPluginInstanceId(),
                            enabled == null ? null : enabled.getName(),
                            plugin.notificationPluginId().equals(settings.defaultUserNotificationPluginId()),
                            plugin.notificationPluginId().equals(settings.defaultSystemNotificationPluginId()));
                })
                .toList();
    }

    /**
     * 管理列表包含已禁用实例；列表项不返回配置值和密钥。
     *
     * @return 通知源列表
     */
    public List<NotificationSourceSummaryResp> listSources() {
        return managementService.listAllIncludingDisabled().stream()
                .map(this::toSummary)
                .toList();
    }

    /**
     * 查询通知源详情。
     *
     * @param instanceId 实例业务标识
     * @return 字段级配置视图
     */
    public NotificationSourceDetailResp getSource(String instanceId) {
        return toDetail(load(instanceId));
    }

    /**
     * 查询通知全局设置。
     *
     * @return 用户默认插件、系统默认插件和系统收件人
     */
    public NotificationSettingsResp getSettings() {
        var settings = settingService.getSettings();
        return new NotificationSettingsResp(
                settings.defaultUserNotificationPluginId(),
                settings.defaultSystemNotificationPluginId(),
                settings.defaultSystemNotificationRecipient());
    }

    /**
     * 设置或清空用户通知默认插件。设置时要求插件实现用户通知能力且至少有一个启用实例。
     *
     * @param request 用户默认插件请求；插件标识为空表示清空
     * @return 更新后的设置
     * @throws BusinessException 请求为空、插件未加载、插件不支持用户通知或没有启用实例时抛出
     */
    @Transactional
    public NotificationSettingsResp setDefaultUserPlugin(SetDefaultUserNotificationPluginReq request) {
        if (request == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "request body: REQUIRED");
        }
        var settings = settingService.setDefaultUserPlugin(request.notificationPluginId());
        return new NotificationSettingsResp(
                settings.defaultUserNotificationPluginId(),
                settings.defaultSystemNotificationPluginId(),
                settings.defaultSystemNotificationRecipient());
    }

    /**
     * 设置或清空系统通知默认插件。设置时要求插件实现系统通知能力、至少有一个启用实例，
     * 并在插件要求收件人时提供收件人。
     *
     * @param request 系统默认插件请求；插件标识为空表示清空系统默认和收件人
     * @return 更新后的设置
     * @throws BusinessException 请求为空、插件未加载、插件不支持系统通知、没有启用实例或缺少收件人时抛出
     */
    @Transactional
    public NotificationSettingsResp setDefaultSystemPlugin(SetDefaultSystemNotificationPluginReq request) {
        if (request == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "request body: REQUIRED");
        }
        var settings = settingService.setDefaultSystemPlugin(
                request.notificationPluginId(), request.recipient());
        return new NotificationSettingsResp(
                settings.defaultUserNotificationPluginId(),
                settings.defaultSystemNotificationPluginId(),
                settings.defaultSystemNotificationRecipient());
    }

    /**
     * 创建通知源：校验宿主字段和插件 schema，且始终以禁用状态落库。
     *
     * @param request 创建请求
     * @return 创建后的详情
     * @throws BusinessException 字段非法、实例已存在或插件配置校验失败时抛出
     */
    @Transactional
    public NotificationSourceDetailResp create(CreateNotificationSourceReq request) {
        if (request == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "request body: REQUIRED");
        }

        String instanceId = requireInstanceId(request.notificationPluginInstanceId());
        String pluginId = requirePluginId(request.notificationPluginId());
        String name = requireName(request.name());

        PluginConfigSchema schema = requireSchema(pluginId);
        Map<String, Object> configValues = request.configValues() == null ? Map.of() : request.configValues();
        ObjectNode attributes = buildForCreate(schema, configValues);

        NotificationPluginInstanceBo created = managementService.create(new CreateNotificationInstanceCommand(
                instanceId, pluginId, name, configCodec.serialize(attributes)));
        return toDetail(created);
    }

    /**
     * 修改通知源：schema 合并在本层，不可变校验与落库委托域管理服务。
     *
     * @param instanceId 实例业务标识
     * @param request    修改请求
     * @return 修改后的详情
     * @throws BusinessException 实例不存在、身份字段被修改或配置校验失败时抛出
     */
    @Transactional
    public NotificationSourceDetailResp update(String instanceId, UpdateNotificationSourceReq request) {
        if (request == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "request body: REQUIRED");
        }
        NotificationPluginInstanceBo instance = load(instanceId);

        // 身份字段不可变须在 schema 合并之前拒绝，与收口前错误优先级保持一致（域服务仍会复核）。
        if (request.notificationPluginInstanceId() != null
                && !request.notificationPluginInstanceId().equals(instanceId)) {
            throw fieldError("notificationPluginInstanceId", "IMMUTABLE");
        }
        if (request.notificationPluginId() != null
                && !request.notificationPluginId().equals(instance.getNotificationPluginId())) {
            throw fieldError("notificationPluginId", "IMMUTABLE");
        }

        PluginConfigSchemaDescriptor descriptor = schemaCatalog.find(instance.getNotificationPluginId());
        Map<String, Object> configValues = request.configValues();
        String attributes = null;
        if (descriptor.isAvailable()) {
            ObjectNode merged = mergeForUpdate(descriptor.schema(),
                    instance.getNotificationPluginAttributes(),
                    configValues == null ? Map.of() : configValues);
            attributes = configCodec.serialize(merged);
        } else if (configValues != null && !configValues.isEmpty()) {
            throw fieldError("configValues", "SCHEMA_UNAVAILABLE");
        }

        NotificationPluginInstanceBo updated = managementService.update(instanceId,
                new UpdateNotificationInstanceCommand(
                        request.notificationPluginInstanceId(),
                        request.notificationPluginId(),
                        request.name(),
                        attributes));
        return toDetail(updated);
    }

    /**
     * 启用或禁用通知源。启用时同插件已有其他启用实例则直接拒绝，不自动让位。
     *
     * @param instanceId 实例业务标识
     * @param enabled    是否启用
     * @return 更新后的摘要
     * @throws BusinessException enabled 缺失、实例不存在或同插件已有启用实例时抛出
     */
    @Transactional
    public NotificationSourceSummaryResp setEnabled(String instanceId, Boolean enabled) {
        if (enabled == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "enabled: REQUIRED");
        }
        return toSummary(managementService.setEnabled(instanceId, enabled));
    }

    /**
     * 永久删除通知源。删除默认插件的最后一个启用实例后，默认设置保留但进入不可用状态。
     *
     * @param instanceId 实例业务标识
     */
    @Transactional
    public void delete(String instanceId) {
        managementService.delete(instanceId);
    }

    /**
     * 按实例标识测试发送；允许使用禁用实例，且不改变启用状态、默认设置或系统收件人。
     *
     * @param instanceId 实例业务标识
     * @param request    测试发送请求
     * @return 实际使用的插件与实例
     * @throws BusinessException 实例不存在、插件未加载、类别不支持、收件人非法或发送失败时抛出
     */
    public NotificationSendResp testSend(String instanceId, TestNotificationReq request) {
        if (request == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "request body: REQUIRED");
        }
        NotificationPluginInstanceBo instance = load(instanceId);
        NotificationPlugin plugin = requireLoadedPlugin(instance.getNotificationPluginId());
        NotificationCategory category = resolveTestCategory(plugin, request.category());
        NotificationSendResult result = switch (category) {
            case USER -> notificationService.sendUserToInstance(instanceId,
                    new UserNotificationMessage(request.recipient(), request.title(), request.content()));
            case SYSTEM -> notificationService.sendSystemToInstance(instanceId,
                    new SystemNotificationMessage(request.recipient(), request.title(), request.content()));
        };
        return new NotificationSendResp(result.notificationPluginId(), result.notificationPluginInstanceId());
    }

    /** 按插件实现的能力接口推导支持的通知类别，不维护额外类别字段。 */
    private List<NotificationCategory> supportedCategories(NotificationPlugin plugin) {
        if (plugin instanceof UserNotificationPlugin && plugin instanceof SystemNotificationPlugin) {
            return List.of(NotificationCategory.USER, NotificationCategory.SYSTEM);
        }
        if (plugin instanceof UserNotificationPlugin) {
            return List.of(NotificationCategory.USER);
        }
        if (plugin instanceof SystemNotificationPlugin) {
            return List.of(NotificationCategory.SYSTEM);
        }
        return List.of();
    }

    private boolean requiresSystemRecipient(NotificationPlugin plugin) {
        return plugin instanceof SystemNotificationPlugin systemPlugin
                && systemPlugin.requiresSystemRecipient();
    }

    private boolean supports(NotificationPlugin plugin, NotificationCategory category) {
        return switch (category) {
            case USER -> plugin instanceof UserNotificationPlugin;
            case SYSTEM -> plugin instanceof SystemNotificationPlugin;
        };
    }

    /** 单能力插件可推断类别；双能力插件必须明确选择，避免测试请求含义不清。 */
    private NotificationCategory resolveTestCategory(NotificationPlugin plugin,
                                                     NotificationCategory requestedCategory) {
        if (requestedCategory == null) {
            boolean userSupported = plugin instanceof UserNotificationPlugin;
            boolean systemSupported = plugin instanceof SystemNotificationPlugin;
            if (userSupported && systemSupported) {
                throw new BusinessException(CommonErrors.MISSING_PARAMS, "category: REQUIRED");
            }
            if (userSupported) {
                return NotificationCategory.USER;
            }
            if (systemSupported) {
                return NotificationCategory.SYSTEM;
            }
            throw new BusinessException(NotificationSourceErrors.NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED);
        }
        if (!supports(plugin, requestedCategory)) {
            throw new BusinessException(NotificationSourceErrors.NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED);
        }
        return requestedCategory;
    }

    private NotificationPlugin requireLoadedPlugin(String pluginId) {
        return pluginRegistry.findByNotificationPluginId(pluginId)
                .orElseThrow(() -> new BusinessException(NotificationSourceErrors.NOTIFICATION_PLUGIN_NOT_FOUND));
    }

    /** 懒加载实例；不存在统一映射为 NOTIFICATION_SOURCE_NOT_FOUND。 */
    private NotificationPluginInstanceBo load(String instanceId) {
        return managementService.findByIdIncludingDisabled(instanceId)
                .orElseThrow(() -> new BusinessException(NotificationSourceErrors.NOTIFICATION_SOURCE_NOT_FOUND));
    }

    /** 列表摘要不包含配置值，只暴露宿主字段和插件展示信息。 */
    private NotificationSourceSummaryResp toSummary(NotificationPluginInstanceBo instance) {
        NotificationPlugin plugin = pluginRegistry
                .findByNotificationPluginId(instance.getNotificationPluginId())
                .orElse(null);
        return new NotificationSourceSummaryResp(
                instance.getNotificationPluginInstanceId(),
                instance.getNotificationPluginId(),
                instance.getName(),
                plugin == null ? null : plugin.displayName(),
                plugin != null,
                instance.isEnabled());
    }

    private NotificationSourceDetailResp toDetail(NotificationPluginInstanceBo instance) {
        NotificationPlugin plugin = pluginRegistry
                .findByNotificationPluginId(instance.getNotificationPluginId())
                .orElse(null);
        PluginConfigSchemaDescriptor descriptor = schemaCatalog.find(instance.getNotificationPluginId());
        Map<String, Object> configValues = Map.of();
        Map<String, Boolean> secretStates = Map.of();

        // 只暴露 schema 声明的字段：非密钥返回值，密钥只返回 configured 状态。
        if (descriptor.isAvailable()) {
            try {
                configValues = configCodec.visibleValues(descriptor.schema(),
                        instance.getNotificationPluginAttributes());
                secretStates = configCodec.secretStates(descriptor.schema(),
                        instance.getNotificationPluginAttributes());
            } catch (IllegalArgumentException e) {
                log.warn("Stored notification source config is invalid: exception={}",
                        e.getClass().getSimpleName());
                throw new BusinessException(NotificationPluginErrors.INVALID_CONFIG, e.getMessage());
            }
        }

        return new NotificationSourceDetailResp(
                instance.getNotificationPluginInstanceId(),
                instance.getNotificationPluginId(),
                instance.getName(),
                plugin == null ? null : plugin.displayName(),
                plugin != null,
                instance.isEnabled(),
                configValues,
                secretStates);
    }

    /** 把共享 codec 的字段级异常映射为通知源配置错误码。 */
    private ObjectNode buildForCreate(PluginConfigSchema schema, Map<String, Object> configValues) {
        try {
            return configCodec.buildForCreate(schema, configValues,
                    NotificationPluginErrors.INVALID_CONFIG);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(NotificationPluginErrors.INVALID_CONFIG, e.getMessage());
        } catch (IllegalStateException e) {
            log.error("Notification source config serialization failed: exception={}",
                    e.getClass().getSimpleName());
            throw new BusinessException(CommonErrors.INTERNAL_ERROR, e.getMessage());
        }
    }

    /** 把共享 codec 的更新合并异常映射为通知源配置错误码。 */
    private ObjectNode mergeForUpdate(PluginConfigSchema schema,
                                      String existingAttributes,
                                      Map<String, Object> configValues) {
        try {
            return configCodec.mergeForUpdate(schema, existingAttributes, configValues,
                    NotificationPluginErrors.INVALID_CONFIG);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(NotificationPluginErrors.INVALID_CONFIG, e.getMessage());
        } catch (IllegalStateException e) {
            log.error("Notification source config merge failed: exception={}",
                    e.getClass().getSimpleName());
            throw new BusinessException(CommonErrors.INTERNAL_ERROR, e.getMessage());
        }
    }

    /** 创建和改配置都要求插件 schema 可用。 */
    private PluginConfigSchema requireSchema(String pluginId) {
        PluginConfigSchemaDescriptor descriptor = schemaCatalog.find(pluginId);
        if (!descriptor.isAvailable()) {
            throw fieldError("configValues", "SCHEMA_UNAVAILABLE");
        }
        return descriptor.schema();
    }

    /** 实例业务标识会进入管理 API 路径，必须是 URL 安全且稳定的。 */
    private String requireInstanceId(String instanceId) {
        if (instanceId == null || !INSTANCE_ID_PATTERN.matcher(instanceId).matches()) {
            throw new BusinessException(NotificationSourceErrors.INVALID_NOTIFICATION_SOURCE_ID,
                    "notificationPluginInstanceId: INVALID");
        }
        return instanceId;
    }

    /** 插件必须当前已加载；未加载的插件不能新建实例。 */
    private String requirePluginId(String pluginId) {
        if (pluginId == null || pluginId.isBlank()) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "notificationPluginId: REQUIRED");
        }
        if (pluginRegistry.findByNotificationPluginId(pluginId).isEmpty()) {
            throw new BusinessException(NotificationSourceErrors.NOTIFICATION_PLUGIN_NOT_FOUND,
                    "notificationPluginId: PLUGIN_NOT_LOADED");
        }
        return pluginId;
    }

    /** 名称必填；这里只做空白校验。 */
    private String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw fieldError("name", "REQUIRED");
        }
        return name;
    }

    /** 字段级错误只携带字段 key 与错误类型，绝不回显提交值。 */
    private BusinessException fieldError(String field, String error) {
        return new BusinessException(NotificationPluginErrors.INVALID_CONFIG,
                field + ": " + error);
    }
}
