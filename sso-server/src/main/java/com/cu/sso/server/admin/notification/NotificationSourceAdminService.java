package com.cu.sso.server.admin.notification;

import com.cu.sso.notification.core.model.NotificationPluginErrors;
import com.cu.sso.notification.core.NotificationPlugin;
import com.cu.sso.notification.core.NotificationPluginRegistry;
import com.cu.sso.notification.core.SystemNotificationPlugin;
import com.cu.sso.notification.core.UserNotificationPlugin;
import com.cu.sso.notification.core.model.NotificationCategory;
import com.cu.sso.notification.core.model.SystemNotificationMessage;
import com.cu.sso.notification.core.model.UserNotificationMessage;
import com.cu.sso.server.admin.notification.dto.CreateNotificationSourceReq;
import com.cu.sso.server.admin.notification.dto.NotificationPluginCatalogItemResp;
import com.cu.sso.server.admin.notification.dto.NotificationSendResp;
import com.cu.sso.server.admin.notification.dto.NotificationSettingsResp;
import com.cu.sso.server.admin.notification.dto.NotificationSourceDetailResp;
import com.cu.sso.server.admin.notification.dto.NotificationSourceSummaryResp;
import com.cu.sso.server.admin.notification.dto.SetDefaultSystemNotificationPluginReq;
import com.cu.sso.server.admin.notification.dto.SetDefaultUserNotificationPluginReq;
import com.cu.sso.server.admin.notification.dto.TestNotificationReq;
import com.cu.sso.server.admin.notification.dto.UpdateNotificationSourceReq;
import com.cu.sso.server.admin.notification.schema.NotificationPluginConfigSchemaCatalog;
import com.cu.sso.server.admin.pluginconfig.PluginConfigAttributesCodec;
import com.cu.sso.server.admin.pluginconfig.PluginConfigSchema;
import com.cu.sso.server.admin.pluginconfig.PluginConfigSchemaDescriptor;
import com.cu.sso.server.error.BusinessException;
import com.cu.sso.notification.runtime.domain.NotificationPluginInstanceBo;
import com.cu.sso.notification.runtime.repository.NotificationPluginInstanceRepository;
import com.cu.sso.server.notification.service.NotificationSendResult;
import com.cu.sso.server.notification.service.NotificationService;
import com.cu.sso.server.notification.repository.NotificationSettingRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.node.ObjectNode;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import com.cu.sso.server.error.CommonErrors;
import com.cu.sso.server.notification.error.NotificationSourceErrors;

/**
 * 通知源管理服务：插件目录、通知源 CRUD、单启用约束、默认插件和测试发送。
 *
 * <p>宿主只做通用结构校验和单启用判定；SMTP、短信 provider 等渠道语义由插件解释。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
@Service
public class NotificationSourceAdminService {

    /** 实例业务标识会进入管理 API 路径，限制为 URL 安全的小写字符。 */
    private static final Pattern INSTANCE_ID_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9_-]{1,63}$");

    private final NotificationPluginInstanceRepository instanceRepository;

    private final NotificationSettingRepository settingRepository;

    private final NotificationPluginRegistry pluginRegistry;

    private final NotificationPluginConfigSchemaCatalog schemaCatalog;

    private final PluginConfigAttributesCodec configCodec;

    private final NotificationService notificationService;

    public NotificationSourceAdminService(NotificationPluginInstanceRepository instanceRepository,
                                          NotificationSettingRepository settingRepository,
                                          NotificationPluginRegistry pluginRegistry,
                                          NotificationPluginConfigSchemaCatalog schemaCatalog,
                                          PluginConfigAttributesCodec configCodec,
                                          NotificationService notificationService) {
        this.instanceRepository = instanceRepository;
        this.settingRepository = settingRepository;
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
        String defaultUserPluginId = settingRepository.findDefaultUserNotificationPluginId().orElse(null);
        String defaultSystemPluginId = settingRepository.findDefaultSystemNotificationPluginId().orElse(null);
        return pluginRegistry.getAllPlugins().stream()
                .sorted(Comparator.comparing(NotificationPlugin::displayName))
                .map(plugin -> {
                    PluginConfigSchemaDescriptor descriptor = schemaCatalog.find(plugin.notificationPluginId());
                    NotificationPluginInstanceBo enabled = instanceRepository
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
                            plugin.notificationPluginId().equals(defaultUserPluginId),
                            plugin.notificationPluginId().equals(defaultSystemPluginId));
                })
                .toList();
    }

    /**
     * 管理列表包含已禁用实例；列表项不返回配置值和密钥。
     *
     * @return 通知源列表
     */
    public List<NotificationSourceSummaryResp> listSources() {
        return instanceRepository.findAllIncludingDisabled().stream()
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
        return new NotificationSettingsResp(
                settingRepository.findDefaultUserNotificationPluginId().orElse(null),
                settingRepository.findDefaultSystemNotificationPluginId().orElse(null),
                settingRepository.findDefaultSystemNotificationRecipient().orElse(null));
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
        String pluginId = request.notificationPluginId();
        if (pluginId == null || pluginId.isBlank()) {
            settingRepository.clearDefaultUserNotificationPluginId();
            return getSettings();
        }
        NotificationPlugin plugin = requireLoadedPlugin(pluginId);
        if (!(plugin instanceof UserNotificationPlugin)) {
            throw new BusinessException(NotificationSourceErrors.NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED);
        }
        requireEnabledInstance(pluginId);
        settingRepository.saveDefaultUserNotificationPluginId(pluginId);
        return getSettings();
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
        String pluginId = request.notificationPluginId();
        if (pluginId == null || pluginId.isBlank()) {
            settingRepository.clearSystemNotificationDefault();
            return getSettings();
        }
        NotificationPlugin plugin = requireLoadedPlugin(pluginId);
        if (!(plugin instanceof SystemNotificationPlugin systemPlugin)) {
            throw new BusinessException(NotificationSourceErrors.NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED);
        }
        requireEnabledInstance(pluginId);
        if (systemPlugin.requiresSystemRecipient()) {
            String recipient = request.recipient();
            if (recipient == null || recipient.isBlank()) {
                throw new BusinessException(CommonErrors.MISSING_PARAMS, "recipient: REQUIRED");
            }
            settingRepository.saveDefaultSystemNotificationRecipient(recipient.trim());
        } else {
            // 不需要收件人的渠道不应保留旧渠道的收件人，避免后续切换时误用。
            settingRepository.clearDefaultSystemNotificationRecipient();
        }
        settingRepository.saveDefaultSystemNotificationPluginId(pluginId);
        return getSettings();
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

        if (instanceRepository.existsByInstanceId(instanceId)) {
            throw new BusinessException(NotificationSourceErrors.NOTIFICATION_SOURCE_ALREADY_EXISTS,
                    "notificationPluginInstanceId: ALREADY_EXISTS");
        }

        PluginConfigSchema schema = requireSchema(pluginId);
        Map<String, Object> configValues = request.configValues() == null ? Map.of() : request.configValues();
        ObjectNode attributes = buildForCreate(schema, configValues);

        NotificationPluginInstanceBo instance = new NotificationPluginInstanceBo();
        instance.setNotificationPluginInstanceId(instanceId);
        instance.setNotificationPluginId(pluginId);
        instance.setName(name);
        // 创建接口不接收启用参数：新实例一律禁用，启用只能在列表上单独操作。
        instance.setEnabled(false);
        instance.setNotificationPluginAttributes(configCodec.serialize(attributes));
        instanceRepository.insert(instance);

        return toDetail(load(instanceId));
    }

    /**
     * 修改通知源：实例标识与插件标识不可变，启用状态不在此接口修改。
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

        if (request.notificationPluginInstanceId() != null
                && !request.notificationPluginInstanceId().equals(instanceId)) {
            throw fieldError("notificationPluginInstanceId", "IMMUTABLE");
        }
        if (request.notificationPluginId() != null
                && !request.notificationPluginId().equals(instance.getNotificationPluginId())) {
            throw fieldError("notificationPluginId", "IMMUTABLE");
        }

        instance.setName(request.name() == null ? instance.getName() : requireName(request.name()));

        PluginConfigSchemaDescriptor descriptor = schemaCatalog.find(instance.getNotificationPluginId());
        Map<String, Object> configValues = request.configValues();
        if (descriptor.isAvailable()) {
            ObjectNode attributes = mergeForUpdate(descriptor.schema(),
                    instance.getNotificationPluginAttributes(),
                    configValues == null ? Map.of() : configValues);
            instance.setNotificationPluginAttributes(configCodec.serialize(attributes));
        } else if (configValues != null && !configValues.isEmpty()) {
            throw fieldError("configValues", "SCHEMA_UNAVAILABLE");
        }

        instanceRepository.update(instance);
        return toDetail(load(instanceId));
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
        NotificationPluginInstanceBo instance = load(instanceId);
        if (enabled == instance.isEnabled()) {
            return toSummary(instance);
        }

        if (enabled) {
            Optional<NotificationPluginInstanceBo> current = instanceRepository
                    .findEnabledByPluginId(instance.getNotificationPluginId());
            if (current.isPresent()
                    && !current.get().getNotificationPluginInstanceId().equals(instanceId)) {
                throw new BusinessException(NotificationSourceErrors.NOTIFICATION_SOURCE_ALREADY_ENABLED);
            }
            try {
                instanceRepository.updateEnabled(instanceId, true);
            } catch (DataIntegrityViolationException e) {
                // 并发启用时由部分唯一索引兜底，统一映射为业务错误。
                throw new BusinessException(NotificationSourceErrors.NOTIFICATION_SOURCE_ALREADY_ENABLED);
            }
        } else {
            instanceRepository.updateEnabled(instanceId, false);
        }

        instance.setEnabled(enabled);
        return toSummary(instance);
    }

    /**
     * 永久删除通知源。删除默认插件的最后一个启用实例后，默认设置保留但进入不可用状态。
     *
     * @param instanceId 实例业务标识
     */
    @Transactional
    public void delete(String instanceId) {
        NotificationPluginInstanceBo instance = load(instanceId);
        instanceRepository.deleteByInstanceId(instance.getNotificationPluginInstanceId());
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

    private void requireEnabledInstance(String pluginId) {
        if (instanceRepository.findEnabledByPluginId(pluginId).isEmpty()) {
            throw new BusinessException(NotificationSourceErrors.NOTIFICATION_SOURCE_NOT_ENABLED);
        }
    }

    /** 懒加载实例；不存在统一映射为 NOTIFICATION_SOURCE_NOT_FOUND。 */
    private NotificationPluginInstanceBo load(String instanceId) {
        return instanceRepository.findByInstanceIdIncludingDisabled(instanceId)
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
