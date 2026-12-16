package com.cu.identityhub.admin.application;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.host.application.ApplicationInstanceManagementService;
import com.cu.identityhub.host.application.CreateApplicationInstanceCommand;
import com.cu.identityhub.host.application.UpdateApplicationInstanceCommand;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.application.domain.SystemApplicationConstant;
import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.host.application.error.ApplicationInstanceErrors;
import com.cu.identityhub.host.application.domain.ApplicationIconBizType;
import com.cu.identityhub.host.file.FileErrors;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.file.StoreFileCommand;
import com.cu.identityhub.host.file.FileStreamConsumer;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import com.cu.identityhub.admin.file.PluginDefaultIcons;
import com.cu.identityhub.admin.file.ResolvedIconImage;
import com.cu.identityhub.admin.application.dto.ApplicationPluginCatalogItemResp;
import com.cu.identityhub.admin.application.dto.ApplicationPluginInstanceDetailResp;
import com.cu.identityhub.admin.application.dto.ApplicationPluginInstanceSummaryResp;
import com.cu.identityhub.admin.application.dto.CreateApplicationPluginInstanceReq;
import com.cu.identityhub.admin.application.dto.UpdateApplicationPluginInstanceReq;
import com.cu.identityhub.admin.application.schema.ApplicationPluginConfigSchemaCatalog;
import com.cu.identityhub.admin.pluginconfig.PluginConfigAttributesCodec;
import com.cu.identityhub.admin.pluginconfig.PluginConfigSchema;
import com.cu.identityhub.admin.pluginconfig.PluginConfigSchemaDescriptor;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import tools.jackson.databind.node.ObjectNode;

/**
 * 应用插件实例管理服务：插件目录、schema 驱动的配置校验与 Resp 映射。
 * 实例业务规则（唯一性、不可变、系统应用保护、权限系统绑定）由应用域管理服务承载，
 * 本类只做宿主字段格式校验、插件加载/schema 校验与 HTTP 边界映射。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Service
public class ApplicationPluginInstanceAdminService {

    /** 实例配置读写诊断日志；只记录异常类型，不记录配置值。 */
    private static final Logger log = LoggerFactory.getLogger(ApplicationPluginInstanceAdminService.class);

    /** 实例业务 ID 用于管理路径与登录态，限制为 URL 安全的小写字符。 */
    private static final Pattern INSTANCE_ID_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9_-]{1,63}$");

    /** 实例键最大长度；OAuth2 client_id 与 SAML entityID 都能容纳。 */
    private static final int INSTANCE_KEY_MAX_LENGTH = 255;

    /** 应用实例管理服务（域规则承载方）。 */
    private final ApplicationInstanceManagementService managementService;

    /** 应用插件注册表。 */
    private final ApplicationPluginRegistry pluginRegistry;

    /** 插件配置 schema 目录。 */
    private final ApplicationPluginConfigSchemaCatalog schemaCatalog;

    /** 插件配置编解码器。 */
    private final PluginConfigAttributesCodec configCodec;

    /** 文件存储服务：应用图标的落盘与取流。 */
    private final FileStorageService fileStorageService;

    public ApplicationPluginInstanceAdminService(ApplicationInstanceManagementService managementService,
                                                 ApplicationPluginRegistry pluginRegistry,
                                                 ApplicationPluginConfigSchemaCatalog schemaCatalog,
                                                 PluginConfigAttributesCodec configCodec,
                                                 FileStorageService fileStorageService) {
        this.managementService = managementService;
        this.pluginRegistry = pluginRegistry;
        this.schemaCatalog = schemaCatalog;
        this.configCodec = configCodec;
        this.fileStorageService = fileStorageService;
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

    /** 管理列表包含普通禁用实例，排除系统内置应用；不返回任何插件配置值。 */
    public List<ApplicationPluginInstanceSummaryResp> listInstances() {
        return listSummaries(false);
    }

    /** 系统应用列表只返回内部系统应用（管理端、用户端）；不返回任何插件配置值。 */
    public List<ApplicationPluginInstanceSummaryResp> listSystemInstances() {
        return listSummaries(true);
    }

    /** 两个列表接口共用过滤与映射逻辑，仅系统应用谓词相反。 */
    private List<ApplicationPluginInstanceSummaryResp> listSummaries(boolean systemOnly) {
        // 系统应用是两端登录入口，不作为普通应用出现在管理列表中；专用列表只承载系统应用供系统应用授权页读取。
        return managementService.listAllIncludingDisabled().stream()
                .filter(instance -> SystemApplicationConstant.isSystem(
                        instance.getApplicationPluginInstanceId()) == systemOnly)
                .map(this::toSummary)
                .toList();
    }

    public ApplicationPluginInstanceDetailResp getInstance(String instanceId) {
        return toDetail(load(instanceId));
    }

    /**
     * 创建应用实例：校验宿主字段与插件 schema，再委托域管理服务落库。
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

        PluginConfigSchema schema = requireSchema(pluginId);
        Map<String, Object> configValues = request.configValues() == null ? Map.of() : request.configValues();
        ObjectNode attributes = buildForCreate(schema, configValues);

        // 未提交该字段按不要求处理：存量调用方漏传时不能把应用误设为要求第二步而锁死登录。
        boolean requireSecondAuth = Boolean.TRUE.equals(request.requireSecondAuth());
        ApplicationPluginInstanceBo created = managementService.create(new CreateApplicationInstanceCommand(
                instanceId, pluginId, instanceKey, name, enabled, requireSecondAuth,
                configCodec.serialize(attributes), request.systemId(), request.iconFileId()));
        return toDetail(created);
    }

    /**
     * 修改应用实例：实例标识、插件标识和实例键不可变校验与配置合并在此分工——
     * schema 合并在本层，落库与不可变规则在域管理服务。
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

        // 身份字段不可变须在 schema 合并之前拒绝，与收口前错误优先级保持一致（域服务仍会复核）。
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

        PluginConfigSchemaDescriptor descriptor = schemaCatalog.find(instance.getApplicationPluginId());
        Map<String, Object> configValues = request.configValues();
        String attributes = null;
        if (descriptor.isAvailable()) {
            ObjectNode merged = mergeForUpdate(
                    descriptor.schema(),
                    instance.getApplicationPluginAttributes(),
                    configValues == null ? Map.of() : configValues);
            attributes = configCodec.serialize(merged);
        } else if (configValues != null && !configValues.isEmpty()) {
            throw fieldError("configValues", "SCHEMA_UNAVAILABLE");
        }

        ApplicationPluginInstanceBo updated = managementService.update(instanceId,
                new UpdateApplicationInstanceCommand(
                        request.applicationPluginInstanceId(),
                        request.applicationPluginId(),
                        request.applicationPluginInstanceKey(),
                        request.name(),
                        request.systemId(),
                        attributes,
                        request.requireSecondAuth()));
        return toDetail(updated);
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
        return toSummary(managementService.setEnabled(instanceId, enabled));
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
        return toSummary(managementService.setSystemId(instanceId, systemId));
    }

    /**
     * 上传并绑定应用图标：先经文件服务落盘，再委托域服务设置图标引用
     * （系统应用守卫与文件就绪/类型校验在域服务内完成）。
     *
     * @throws BusinessException 实例不存在、为系统应用、文件类型/大小不符策略或存储失败时抛出
     */
    @Transactional
    public ApplicationPluginInstanceDetailResp uploadIcon(String instanceId, MultipartFile file, Long actorUserId) {
        load(instanceId);
        // 系统应用在本层先拦截再落盘：域服务的系统应用守卫在绑定阶段才拒绝，
        // 若先落盘则刚上传的文件无人引用、成为孤儿。域守卫仍保留作纵深防御。
        if (SystemApplicationConstant.isSystem(instanceId)) {
            throw new BusinessException(ApplicationInstanceErrors.SYSTEM_APPLICATION_PROTECTED,
                    "applicationPluginInstanceId: SYSTEM_PROTECTED");
        }
        StoredFileView stored;
        try (InputStream content = file.getInputStream()) {
            stored = fileStorageService.store(new StoreFileCommand(
                    content, file.getOriginalFilename(), ApplicationIconBizType.APPLICATION_ICON, actorUserId));
        } catch (IOException e) {
            throw new BusinessException(FileErrors.STORAGE_FAILURE, ErrorCategory.UNAVAILABLE,
                    "upload stream unreadable");
        }
        return toDetail(managementService.setIconFileId(instanceId, stored.id()));
    }

    /**
     * 清除应用图标引用（旧图标文件由域服务在提交后回收）。
     *
     * @throws BusinessException 实例不存在或为系统应用时抛出
     */
    @Transactional
    public ApplicationPluginInstanceDetailResp clearIcon(String instanceId) {
        return toDetail(managementService.setIconFileId(instanceId, null));
    }

    /**
     * 解析应用有效图片：自定义图优先，其次所属插件默认图，两者皆无按文件不存在处理。
     *
     * @throws BusinessException 实例不存在或两者皆无图片时抛出
     */
    public ResolvedIconImage resolveIcon(String instanceId) {
        ApplicationPluginInstanceBo instance = load(instanceId);
        Long iconFileId = instance.getIconFileId();
        if (iconFileId != null) {
            Optional<StoredFileView> metadata = fileStorageService.getMetadata(iconFileId);
            if (metadata.isPresent()) {
                return new ResolvedIconImage(metadata.get(), null);
            }
            // 自定义文件已不可达时不阻断展示，回退插件默认图。
        }
        Optional<ApplicationPlugin> plugin = pluginRegistry
                .findByApplicationPluginId(instance.getApplicationPluginId());
        return plugin.flatMap(p -> PluginDefaultIcons.readDefaultIcon(p, p.defaultIconLocation()))
                .orElseThrow(() -> new BusinessException(FileErrors.FILE_NOT_FOUND, ErrorCategory.NOT_FOUND,
                        "file: NOT_FOUND"));
    }

    /**
     * 回调式读取自定义图标内容：流由文件服务打开并在回调后关闭，调用方不负责关流。
     * 调用方须先经 {@link #resolveIcon(String)} 取到文件 ID，保证响应头与响应体来自同一次解析。
     *
     * @param fileId   图标文件 ID（来自同一次解析的元数据视图）
     * @param consumer 内容消费者
     * @throws BusinessException 存储读取失败时抛出
     * @throws IOException 消费者读写失败时抛出
     */
    public void streamIcon(long fileId, FileStreamConsumer consumer) throws IOException {
        fileStorageService.read(fileId, consumer);
    }

    /**
     * 永久删除实例；种子脚本由 seed_state 保护，不会在重启时复活。
     *
     * @throws BusinessException 实例不存在或为受保护的系统应用时抛出
     */
    @Transactional
    public void delete(String instanceId) {
        managementService.delete(instanceId);
    }

    /** 懒加载实例；不存在统一映射为 APPLICATION_PLUGIN_INSTANCE_NOT_FOUND。 */
    private ApplicationPluginInstanceBo load(String instanceId) {
        return managementService.findByIdIncludingDisabled(instanceId)
                .orElseThrow(() -> new BusinessException(ApplicationInstanceErrors.APPLICATION_PLUGIN_INSTANCE_NOT_FOUND));
    }

    private ApplicationPluginInstanceSummaryResp toSummary(ApplicationPluginInstanceBo instance) {
        com.cu.identityhub.plugin.application.core.ApplicationPlugin plugin = pluginRegistry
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
                instance.isRequireSecondAuth(),
                instance.getSystemId());
    }

    private ApplicationPluginInstanceDetailResp toDetail(ApplicationPluginInstanceBo instance) {
        com.cu.identityhub.plugin.application.core.ApplicationPlugin plugin = pluginRegistry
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
                log.warn("Stored application instance config is invalid: exception={}",
                        e.getClass().getSimpleName());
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
                instance.isRequireSecondAuth(),
                instance.getSystemId(),
                instance.getIconFileId(),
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
            log.error("Application instance config serialization failed: exception={}",
                    e.getClass().getSimpleName());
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
            log.error("Application instance config merge failed: exception={}",
                    e.getClass().getSimpleName());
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
