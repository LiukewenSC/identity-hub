package com.cu.identityhub.host.notification.internal.service;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.host.notification.CreateNotificationInstanceCommand;
import com.cu.identityhub.host.notification.NotificationInstanceManagementService;
import com.cu.identityhub.host.notification.UpdateNotificationInstanceCommand;
import com.cu.identityhub.host.notification.domain.NotificationPluginInstanceBo;
import com.cu.identityhub.host.notification.error.NotificationSourceErrors;
import com.cu.identityhub.host.notification.internal.repository.NotificationPluginInstanceRepository;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginErrors;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;

/**
 * 通知源实例管理服务实现：承载宿主字段校验、唯一性、不可变与单启用规则；
 * 插件是否已加载及配置 schema 校验由管理端在调用前完成。
 *
 * @author kewen
 * @since 2026-12-11
 */
public class DefaultNotificationInstanceManagementService implements NotificationInstanceManagementService {

    /** 并发启用冲突诊断日志；只记录异常类型。 */
    private static final Logger log = LoggerFactory.getLogger(DefaultNotificationInstanceManagementService.class);

    /** 实例业务标识会进入管理 API 路径，限制为 URL 安全的小写字符。 */
    private static final Pattern INSTANCE_ID_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9_-]{1,63}$");

    /** 通知源实例仓储。 */
    private final NotificationPluginInstanceRepository instanceRepository;

    /**
     * 构造管理服务。
     *
     * @param instanceRepository 通知源实例仓储
     */
    public DefaultNotificationInstanceManagementService(NotificationPluginInstanceRepository instanceRepository) {
        this.instanceRepository = instanceRepository;
    }

    @Override
    public List<NotificationPluginInstanceBo> listAllIncludingDisabled() {
        return instanceRepository.findAllIncludingDisabled();
    }

    @Override
    public Optional<NotificationPluginInstanceBo> findByIdIncludingDisabled(String notificationPluginInstanceId) {
        return instanceRepository.findByInstanceIdIncludingDisabled(notificationPluginInstanceId);
    }

    @Override
    public Optional<NotificationPluginInstanceBo> findEnabledByPluginId(String notificationPluginId) {
        return instanceRepository.findEnabledByPluginId(notificationPluginId);
    }

    @Override
    @Transactional
    public NotificationPluginInstanceBo create(CreateNotificationInstanceCommand command) {
        // 空命令按参数缺失拒绝（VALIDATION），禁止解引用时逸出裸 NPE 变 500。
        if (command == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "command: REQUIRED");
        }
        String instanceId = requireInstanceId(command.notificationPluginInstanceId());
        String pluginId = requirePluginId(command.notificationPluginId());
        String name = requireName(command.name());

        if (instanceRepository.existsByInstanceId(instanceId)) {
            throw new BusinessException(NotificationSourceErrors.NOTIFICATION_SOURCE_ALREADY_EXISTS,
                    "notificationPluginInstanceId: ALREADY_EXISTS");
        }

        NotificationPluginInstanceBo instance = new NotificationPluginInstanceBo();
        instance.setNotificationPluginInstanceId(instanceId);
        instance.setNotificationPluginId(pluginId);
        instance.setName(name);
        // 创建不接收启用参数：新实例一律禁用，启用只能单独操作。
        instance.setEnabled(false);
        instance.setNotificationPluginAttributes(command.notificationPluginAttributes());
        try {
            instanceRepository.insert(instance);
        } catch (DuplicateKeyException e) {
            // 先查后插存在竞态窗口，并发重复提交由唯一键兜底，统一映射为既有已存在业务错误而非 500。
            throw new BusinessException(NotificationSourceErrors.NOTIFICATION_SOURCE_ALREADY_EXISTS,
                    "notificationPluginInstanceId: ALREADY_EXISTS");
        }
        return load(instanceId);
    }

    @Override
    @Transactional
    public NotificationPluginInstanceBo update(String notificationPluginInstanceId,
                                               UpdateNotificationInstanceCommand command) {
        if (command == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "command: REQUIRED");
        }
        NotificationPluginInstanceBo instance = load(notificationPluginInstanceId);

        if (command.requestedNotificationPluginInstanceId() != null
                && !command.requestedNotificationPluginInstanceId().equals(notificationPluginInstanceId)) {
            throw fieldError("notificationPluginInstanceId", "IMMUTABLE");
        }
        if (command.requestedNotificationPluginId() != null
                && !command.requestedNotificationPluginId().equals(instance.getNotificationPluginId())) {
            throw fieldError("notificationPluginId", "IMMUTABLE");
        }

        if (command.name() != null) {
            instance.setName(requireName(command.name()));
        }
        if (command.notificationPluginAttributes() != null) {
            instance.setNotificationPluginAttributes(command.notificationPluginAttributes());
        }

        instanceRepository.update(instance);
        return load(notificationPluginInstanceId);
    }

    @Override
    @Transactional
    public NotificationPluginInstanceBo setEnabled(String notificationPluginInstanceId, boolean enabled) {
        NotificationPluginInstanceBo instance = load(notificationPluginInstanceId);
        if (enabled == instance.isEnabled()) {
            return instance;
        }

        if (enabled) {
            Optional<NotificationPluginInstanceBo> current = instanceRepository
                    .findEnabledByPluginId(instance.getNotificationPluginId());
            if (current.isPresent()
                    && !current.get().getNotificationPluginInstanceId().equals(notificationPluginInstanceId)) {
                throw new BusinessException(NotificationSourceErrors.NOTIFICATION_SOURCE_ALREADY_ENABLED);
            }
            try {
                instanceRepository.updateEnabled(notificationPluginInstanceId, true);
            } catch (DataIntegrityViolationException e) {
                // 并发启用时由部分唯一索引兜底，统一映射为业务错误。
                log.warn("Concurrent notification source enable rejected: exception={}",
                        e.getClass().getSimpleName());
                throw new BusinessException(NotificationSourceErrors.NOTIFICATION_SOURCE_ALREADY_ENABLED);
            }
        } else {
            instanceRepository.updateEnabled(notificationPluginInstanceId, false);
        }

        instance.setEnabled(enabled);
        return instance;
    }

    @Override
    @Transactional
    public void delete(String notificationPluginInstanceId) {
        NotificationPluginInstanceBo instance = load(notificationPluginInstanceId);
        instanceRepository.deleteByInstanceId(instance.getNotificationPluginInstanceId());
    }

    /** 按业务标识懒加载；不存在统一映射为 not found 错误。 */
    private NotificationPluginInstanceBo load(String instanceId) {
        return instanceRepository.findByInstanceIdIncludingDisabled(instanceId)
                .orElseThrow(() -> new BusinessException(NotificationSourceErrors.NOTIFICATION_SOURCE_NOT_FOUND));
    }

    /** 实例业务标识会进入管理 API 路径，必须是 URL 安全且稳定的。 */
    private String requireInstanceId(String instanceId) {
        if (instanceId == null || !INSTANCE_ID_PATTERN.matcher(instanceId).matches()) {
            throw new BusinessException(NotificationSourceErrors.INVALID_NOTIFICATION_SOURCE_ID,
                    "notificationPluginInstanceId: INVALID");
        }
        return instanceId;
    }

    /** 插件标识必填（是否已加载由管理端校验）。 */
    private String requirePluginId(String pluginId) {
        if (pluginId == null || pluginId.isBlank()) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "notificationPluginId: REQUIRED");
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
