package com.cu.identityhub.host.application.internal.service;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.host.application.ApplicationInstanceManagementService;
import com.cu.identityhub.host.application.CreateApplicationInstanceCommand;
import com.cu.identityhub.host.application.UpdateApplicationInstanceCommand;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.application.domain.SystemApplicationConstant;
import com.cu.identityhub.host.application.error.ApplicationInstanceErrors;
import com.cu.identityhub.host.application.internal.repository.ApplicationAccessGrantRepository;
import com.cu.identityhub.host.application.internal.repository.ApplicationPluginInstanceRepository;
import com.cu.identityhub.host.application.domain.ApplicationIconBizType;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSystemService;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 应用实例管理服务实现：承载宿主字段校验、唯一性、不可变与系统应用保护规则，
 * 插件私有配置的 schema 校验由管理端在调用前完成，本类不解释协议语义。
 *
 * @author kewen
 * @since 2026-12-11
 */
public class DefaultApplicationInstanceManagementService implements ApplicationInstanceManagementService {

    /** 服务日志：只记录文件 ID 与失败类型，不记录文件内容或存储信息。 */
    private static final Logger log = LoggerFactory.getLogger(DefaultApplicationInstanceManagementService.class);

    /** 实例业务 ID 用于管理路径与登录态，限制为 URL 安全的小写字符。 */
    private static final Pattern INSTANCE_ID_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9_-]{1,63}$");

    /** 实例键最大长度；OAuth2 client_id 与 SAML entityID 都能容纳。 */
    private static final int INSTANCE_KEY_MAX_LENGTH = 255;

    /** 应用实例仓储。 */
    private final ApplicationPluginInstanceRepository instanceRepository;

    /** 权限系统服务（绑定校验）。 */
    private final PermissionSystemService permissionSystemService;

    /** 准入行仓储（绑定守卫与删除联动）。 */
    private final ApplicationAccessGrantRepository accessGrantRepository;

    /** 文件存储服务，仅用于图标文件就绪/类型校验与旧图标回收。 */
    private final FileStorageService fileStorageService;

    /**
     * 构造管理服务。
     *
     * @param instanceRepository    应用实例仓储
     * @param permissionSystemService 权限系统服务
     * @param accessGrantRepository 准入行仓储
     * @param fileStorageService    文件存储服务
     */
    public DefaultApplicationInstanceManagementService(ApplicationPluginInstanceRepository instanceRepository,
                                                       PermissionSystemService permissionSystemService,
                                                       ApplicationAccessGrantRepository accessGrantRepository,
                                                       FileStorageService fileStorageService) {
        this.instanceRepository = instanceRepository;
        this.permissionSystemService = permissionSystemService;
        this.accessGrantRepository = accessGrantRepository;
        this.fileStorageService = fileStorageService;
    }

    @Override
    public List<ApplicationPluginInstanceBo> listAllIncludingDisabled() {
        return instanceRepository.findAllIncludingDisabled();
    }

    @Override
    public Optional<ApplicationPluginInstanceBo> findByIdIncludingDisabled(String applicationPluginInstanceId) {
        return instanceRepository.findByApplicationPluginInstanceIdIncludingDisabled(applicationPluginInstanceId);
    }

    @Override
    @Transactional
    public ApplicationPluginInstanceBo create(CreateApplicationInstanceCommand command) {
        String instanceId = requireInstanceId(command.applicationPluginInstanceId());
        String pluginId = requirePluginId(command.applicationPluginId());
        String instanceKey = requireInstanceKey(command.applicationPluginInstanceKey());
        String name = requireName(command.name());

        if (instanceRepository.existsByApplicationPluginInstanceId(instanceId)) {
            throw new BusinessException(ApplicationInstanceErrors.APPLICATION_PLUGIN_INSTANCE_ALREADY_EXISTS,
                    "applicationPluginInstanceId: ALREADY_EXISTS");
        }
        if (instanceRepository.existsByApplicationPluginIdAndKey(pluginId, instanceKey)) {
            throw new BusinessException(ApplicationInstanceErrors.APPLICATION_PLUGIN_INSTANCE_ALREADY_EXISTS,
                    "applicationPluginInstanceKey: ALREADY_EXISTS");
        }

        ApplicationPluginInstanceBo instance = new ApplicationPluginInstanceBo();
        instance.setApplicationPluginInstanceId(instanceId);
        instance.setApplicationPluginId(pluginId);
        instance.setApplicationPluginInstanceKey(instanceKey);
        instance.setName(name);
        instance.setEnabled(command.enabled());
        // 登录策略是宿主字段：随创建命令显式落库，未声明时命令即为 false，
        // 与数据库列默认值一致，不会把存量应用误设为要求第二步。
        instance.setRequireSecondAuth(command.requireSecondAuth());
        instance.setApplicationPluginAttributes(command.applicationPluginAttributes());
        if (command.systemId() != null) {
            requireBindableSystem(command.systemId());
            instance.setSystemId(command.systemId());
        }
        if (command.iconFileId() != null) {
            requireIconFile(command.iconFileId());
            instance.setIconFileId(command.iconFileId());
        }

        try {
            instanceRepository.insert(instance);
        } catch (DuplicateKeyException e) {
            // 先查后插存在竞态窗口，并发重复提交由唯一键兜底，统一映射为既有已存在业务错误而非 500；
            // 实例标识与插件+键两唯一键同属一错误码，竞态时统一以实例标识字段表述。
            throw new BusinessException(ApplicationInstanceErrors.APPLICATION_PLUGIN_INSTANCE_ALREADY_EXISTS,
                    "applicationPluginInstanceId: ALREADY_EXISTS");
        }
        return load(instanceId);
    }

    @Override
    @Transactional
    public ApplicationPluginInstanceBo update(String applicationPluginInstanceId,
                                              UpdateApplicationInstanceCommand command) {
        ApplicationPluginInstanceBo instance = load(applicationPluginInstanceId);
        // 系统应用是两端登录入口，禁止经管理面修改其名称、配置与绑定，避免误改锁死入口。
        if (SystemApplicationConstant.isSystem(instance.getApplicationPluginInstanceId())) {
            throw new BusinessException(ApplicationInstanceErrors.SYSTEM_APPLICATION_PROTECTED,
                    "applicationPluginInstanceId: SYSTEM_PROTECTED");
        }

        if (command.requestedApplicationPluginInstanceId() != null
                && !command.requestedApplicationPluginInstanceId().equals(applicationPluginInstanceId)) {
            throw fieldError("applicationPluginInstanceId", "IMMUTABLE");
        }
        if (command.requestedApplicationPluginId() != null
                && !command.requestedApplicationPluginId().equals(instance.getApplicationPluginId())) {
            throw fieldError("applicationPluginId", "IMMUTABLE");
        }
        if (command.requestedApplicationPluginInstanceKey() != null
                && !command.requestedApplicationPluginInstanceKey().equals(instance.getApplicationPluginInstanceKey())) {
            throw fieldError("applicationPluginInstanceKey", "IMMUTABLE");
        }

        if (command.name() != null) {
            instance.setName(requireName(command.name()));
        }
        if (command.systemId() != null) {
            // 换绑须先清理角色型准入行（行内系统引用等于原绑定，换绑后将失效为悬空引用）。
            requireNoRoleAccessRowsOnBindingChange(instance, command.systemId());
            requireBindableSystem(command.systemId());
            instance.setSystemId(command.systemId());
        }
        if (command.applicationPluginAttributes() != null) {
            instance.setApplicationPluginAttributes(command.applicationPluginAttributes());
        }
        if (command.requireSecondAuth() != null) {
            // null 表示本次修改不携带该字段（保持现值），与其它可空更新字段的语义一致，
            // 避免调用方漏传时把已开启的应用静默重置为不要求第二步。
            instance.setRequireSecondAuth(command.requireSecondAuth());
        }

        instanceRepository.update(instance);
        return load(applicationPluginInstanceId);
    }

    @Override
    @Transactional
    public ApplicationPluginInstanceBo setEnabled(String applicationPluginInstanceId, boolean enabled) {
        ApplicationPluginInstanceBo instance = load(applicationPluginInstanceId);
        // 系统应用被停用将导致两端无法登录，拒绝停用以保证入口可用。
        if (SystemApplicationConstant.isSystem(instance.getApplicationPluginInstanceId()) && !enabled) {
            throw new BusinessException(ApplicationInstanceErrors.SYSTEM_APPLICATION_PROTECTED,
                    "applicationPluginInstanceId: SYSTEM_PROTECTED");
        }
        instanceRepository.updateEnabled(instance.getApplicationPluginInstanceId(), enabled);
        instance.setEnabled(enabled);
        return instance;
    }

    @Override
    @Transactional
    public ApplicationPluginInstanceBo setSystemId(String applicationPluginInstanceId, Long systemId) {
        ApplicationPluginInstanceBo instance = load(applicationPluginInstanceId);
        // 系统应用不参与普通应用的权限系统绑定变更，与编辑守卫保持一致。
        if (SystemApplicationConstant.isSystem(instance.getApplicationPluginInstanceId())) {
            throw new BusinessException(ApplicationInstanceErrors.SYSTEM_APPLICATION_PROTECTED,
                    "applicationPluginInstanceId: SYSTEM_PROTECTED");
        }
        requireNoRoleAccessRowsOnBindingChange(instance, systemId);
        if (systemId != null) {
            requireBindableSystem(systemId);
        }
        instanceRepository.updateSystemId(instance.getApplicationPluginInstanceId(), systemId);
        instance.setSystemId(systemId);
        return instance;
    }

    /**
     * 设置或清除图标引用（与权限系统绑定同形的独立更新路径，null 表示清除）。
     * 旧图标在事务提交后回收：先提交 DB 引用再删文件，避免回滚后引用指向已删文件；
     * 回收失败只告警，残留孤儿文件由文件清扫兜底。
     */
    @Override
    @Transactional
    public ApplicationPluginInstanceBo setIconFileId(String applicationPluginInstanceId, Long iconFileId) {
        ApplicationPluginInstanceBo instance = load(applicationPluginInstanceId);
        // 系统应用图标同样属于受保护的宿主字段，与普通修改守卫保持一致。
        if (SystemApplicationConstant.isSystem(instance.getApplicationPluginInstanceId())) {
            throw new BusinessException(ApplicationInstanceErrors.SYSTEM_APPLICATION_PROTECTED,
                    "applicationPluginInstanceId: SYSTEM_PROTECTED");
        }
        if (iconFileId != null) {
            requireIconFile(iconFileId);
        }
        Long oldIconFileId = instance.getIconFileId();
        instanceRepository.updateIconFileId(instance.getApplicationPluginInstanceId(), iconFileId);
        instance.setIconFileId(iconFileId);
        if (oldIconFileId != null && !oldIconFileId.equals(iconFileId)) {
            deleteIconFileAfterCommit(oldIconFileId);
        }
        return instance;
    }

    /**
     * 校验目标权限系统可绑定：权限域异常在本域边界统一翻译为业务异常，
     * 避免 `PermissionException` 冒充本域错误码逃逸到管理端（与准入域译法一致）。
     *
     * @param systemId 目标权限系统标识
     * @throws BusinessException 权限系统不存在或不可绑定时抛出
     */
    private void requireBindableSystem(long systemId) {
        try {
            permissionSystemService.requireBindable(systemId);
        } catch (PermissionException e) {
            throw new BusinessException(ApplicationInstanceErrors.APPLICATION_ACCESS_SUBJECT_UNAVAILABLE,
                    "system: SYSTEM_UNAVAILABLE");
        }
    }

    /** 图标文件必须就绪且业务类型为图标类；不满足统一按图标无效拒绝。 */
    private void requireIconFile(long iconFileId) {
        boolean valid = fileStorageService.getMetadata(iconFileId)
                .filter(file -> ApplicationIconBizType.APPLICATION_ICON.equals(file.bizType()))
                .isPresent();
        if (!valid) {
            throw new BusinessException(ApplicationInstanceErrors.ICON_FILE_INVALID,
                    "iconFileId: INVALID");
        }
    }

    /** 事务提交后删除旧图标文件；无事务同步上下文时立即尽力删除。 */
    private void deleteIconFileAfterCommit(long iconFileId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteIconFileQuietly(iconFileId);
                }
            });
        } else {
            deleteIconFileQuietly(iconFileId);
        }
    }

    /** 尽力删除旧图标文件，失败只告警（文件已不可达，留待清扫）。 */
    private void deleteIconFileQuietly(long iconFileId) {
        try {
            fileStorageService.delete(iconFileId);
        } catch (RuntimeException e) {
            log.warn("old icon delete failed fileId={} errorType={}", iconFileId, e.getClass().getSimpleName());
        }
    }

    @Override
    @Transactional
    public void delete(String applicationPluginInstanceId) {
        ApplicationPluginInstanceBo instance = load(applicationPluginInstanceId);
        if (SystemApplicationConstant.isSystem(instance.getApplicationPluginInstanceId())) {
            throw new BusinessException(ApplicationInstanceErrors.SYSTEM_APPLICATION_PROTECTED,
                    "applicationPluginInstanceId: SYSTEM_PROTECTED");
        }
        // 准入行无外键，同事务联动清理避免孤儿行。
        Long iconFileId = instance.getIconFileId();
        accessGrantRepository.deleteByInstanceId(instance.getApplicationPluginInstanceId());
        instanceRepository.deleteByInstanceId(instance.getApplicationPluginInstanceId());
        // 图标引用随实例一并消失：文件在事务提交后回收，与 setIconFileId 更换/清除图标的时序一致；
        // 提交前删除会让回滚后的实例指向已删文件。回收失败只告警，残留孤儿留待后续清扫。
        if (iconFileId != null) {
            deleteIconFileAfterCommit(iconFileId);
        }
    }

    /**
     * 绑定变更守卫：目标绑定与当前不同且存在角色型准入行时拒绝，须先删除角色型准入行。
     * 同值设置（如重复显式绑定当前系统）不是变更，不拦截。
     */
    private void requireNoRoleAccessRowsOnBindingChange(ApplicationPluginInstanceBo instance, Long targetSystemId) {
        if (Objects.equals(instance.getSystemId(), targetSystemId)) {
            return;
        }
        if (accessGrantRepository.countRoleRowsByInstanceId(instance.getApplicationPluginInstanceId()) > 0) {
            throw new BusinessException(ApplicationInstanceErrors.APPLICATION_ACCESS_BINDING_BLOCKED,
                    "systemId: ROLE_GRANTS_EXIST");
        }
    }

    @Override
    public long countBySystemId(long systemId) {
        return instanceRepository.countBySystemId(systemId);
    }

    /** 按业务标识懒加载；不存在统一映射为 not found 错误。 */
    private ApplicationPluginInstanceBo load(String instanceId) {
        return instanceRepository.findByApplicationPluginInstanceIdIncludingDisabled(instanceId)
                .orElseThrow(() -> new BusinessException(
                        ApplicationInstanceErrors.APPLICATION_PLUGIN_INSTANCE_NOT_FOUND));
    }

    /** 校验实例业务标识格式。 */
    private String requireInstanceId(String instanceId) {
        if (instanceId == null || !INSTANCE_ID_PATTERN.matcher(instanceId).matches()) {
            throw new BusinessException(ApplicationInstanceErrors.INVALID_APPLICATION_PLUGIN_INSTANCE_ID,
                    "applicationPluginInstanceId: INVALID");
        }
        return instanceId;
    }

    /** 校验非空白的插件标识（插件是否已加载由管理端校验）。 */
    private String requirePluginId(String pluginId) {
        if (pluginId == null || pluginId.isBlank()) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS,
                    "applicationPluginId: REQUIRED");
        }
        return pluginId;
    }

    /** 校验实例键非空且不超过上限，返回去空白后的值。 */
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

    /** 校验名称非空。 */
    private String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw fieldError("name", "REQUIRED");
        }
        return name;
    }

    /** 构造字段级配置错误。 */
    private BusinessException fieldError(String field, String error) {
        return new BusinessException(ApplicationInstanceErrors.INVALID_APPLICATION_PLUGIN_INSTANCE_CONFIG,
                field + ": " + error);
    }
}
