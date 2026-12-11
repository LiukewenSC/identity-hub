package com.cu.identityhub.host.notification.internal.service;

import com.cu.identityhub.plugin.notification.core.model.NotificationPluginErrors;
import com.cu.identityhub.plugin.notification.core.NotificationPlugin;
import com.cu.identityhub.plugin.notification.core.NotificationPluginRegistry;
import com.cu.identityhub.plugin.notification.core.SystemNotificationPlugin;
import com.cu.identityhub.plugin.notification.core.UserNotificationPlugin;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginInstanceView;
import com.cu.identityhub.plugin.notification.core.model.SystemNotificationMessage;
import com.cu.identityhub.plugin.notification.core.model.UserNotificationMessage;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.host.notification.error.NotificationSourceErrors;
import com.cu.identityhub.host.notification.domain.NotificationPluginInstanceBo;
import com.cu.identityhub.host.notification.internal.repository.NotificationPluginInstanceRepository;
import com.cu.identityhub.host.notification.internal.repository.NotificationSettingRepository;
import com.cu.identityhub.host.notification.service.NotificationSendResult;
import com.cu.identityhub.host.notification.service.SystemNotificationCommand;
import com.cu.identityhub.host.notification.service.UserNotificationCommand;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;

/**
 * 通知发送编排实现：按用户/系统类别解析插件与启用实例、做宿主通用校验、调用插件并记录契约错误。
 *
 * <p>通知发送涉及 SMTP / 短信等外部 I/O，因此发送过程强制在无事务上下文中执行，
 * 避免外部超时拖长调用方数据库事务。收件人格式、provider 配置等渠道语义由插件解释。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public class DefaultNotificationService implements com.cu.identityhub.host.notification.service.NotificationService {

    private static final Logger log = LoggerFactory.getLogger(DefaultNotificationService.class);

    /** 通知插件注册表。 */
    private final NotificationPluginRegistry pluginRegistry;

    /** 通知源实例仓储。 */
    private final NotificationPluginInstanceRepository instanceRepository;

    /** 通知全局设置仓储。 */
    private final NotificationSettingRepository settingRepository;

    /** 强制以无事务方式执行发送的模板。 */
    private final TransactionTemplate noTransactionTemplate;

    /**
     * 构造通知发送服务。
     *
     * @param pluginRegistry      通知插件注册表
     * @param instanceRepository  通知源实例仓储
     * @param settingRepository   通知全局设置仓储
     * @param transactionManager  Spring 事务管理器
     */
    public DefaultNotificationService(NotificationPluginRegistry pluginRegistry,
                               NotificationPluginInstanceRepository instanceRepository,
                               NotificationSettingRepository settingRepository,
                               PlatformTransactionManager transactionManager) {
        this.pluginRegistry = pluginRegistry;
        this.instanceRepository = instanceRepository;
        this.settingRepository = settingRepository;
        this.noTransactionTemplate = new TransactionTemplate(transactionManager);
        this.noTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_NOT_SUPPORTED);
    }

    /**
     * 发送用户通知：插件标识为空时使用用户通知默认插件。
     *
     * @param request 用户通知请求
     * @return 实际使用的插件与实例
     */
    public NotificationSendResult sendUser(UserNotificationCommand request) {
        return noTransactionTemplate.execute(status -> doSendUser(request));
    }

    /**
     * 发送系统通知：插件标识为空时使用系统通知默认插件，收件人来自系统通知默认设置。
     *
     * @param request 系统通知请求
     * @return 实际使用的插件与实例
     */
    public NotificationSendResult sendSystem(SystemNotificationCommand request) {
        return noTransactionTemplate.execute(status -> doSendSystem(request));
    }

    /**
     * 按实例业务标识发送用户通知，允许使用禁用实例；用于管理面测试发送。
     *
     * @param notificationPluginInstanceId 实例业务标识
     * @param message                      用户通知消息
     * @return 实际使用的插件与实例
     */
    public NotificationSendResult sendUserToInstance(String notificationPluginInstanceId,
                                                     UserNotificationMessage message) {
        return noTransactionTemplate.execute(
                status -> doSendUserToInstance(notificationPluginInstanceId, message));
    }

    /**
     * 按实例业务标识发送系统通知，允许使用禁用实例；用于管理面测试发送。
     *
     * @param notificationPluginInstanceId 实例业务标识
     * @param message                      系统通知消息
     * @return 实际使用的插件与实例
     */
    public NotificationSendResult sendSystemToInstance(String notificationPluginInstanceId,
                                                       SystemNotificationMessage message) {
        return noTransactionTemplate.execute(
                status -> doSendSystemToInstance(notificationPluginInstanceId, message));
    }

    /** 解析默认或指定插件，再调用用户通知能力。 */
    private NotificationSendResult doSendUser(UserNotificationCommand request) {
        if (request == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "request body: REQUIRED");
        }
        requireUserMessage(request.message());

        String pluginId = resolvePluginId(request.notificationPluginId(),
                settingRepository.findDefaultUserNotificationPluginId());
        NotificationPlugin plugin = requirePlugin(pluginId);
        if (!(plugin instanceof UserNotificationPlugin userPlugin)) {
            throw new BusinessException(NotificationSourceErrors.NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED);
        }

        NotificationPluginInstanceBo instance = enabledInstance(pluginId);
        NotificationPluginInstanceView view = viewOf(instance);
        return dispatch(instance, () -> userPlugin.send(view, request.message()));
    }

    /** 解析默认或指定插件，再调用系统通知能力并注入管理员配置的收件人。 */
    private NotificationSendResult doSendSystem(SystemNotificationCommand request) {
        if (request == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "request body: REQUIRED");
        }
        requireSystemContent(request.title(), request.content());

        String pluginId = resolvePluginId(request.notificationPluginId(),
                settingRepository.findDefaultSystemNotificationPluginId());
        NotificationPlugin plugin = requirePlugin(pluginId);
        if (!(plugin instanceof SystemNotificationPlugin systemPlugin)) {
            throw new BusinessException(NotificationSourceErrors.NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED);
        }

        NotificationPluginInstanceBo instance = enabledInstance(pluginId);
        String recipient = settingRepository.findDefaultSystemNotificationRecipient().orElse(null);
        if (systemPlugin.requiresSystemRecipient() && isBlank(recipient)) {
            throw new BusinessException(NotificationSourceErrors.NOTIFICATION_SYSTEM_RECIPIENT_NOT_CONFIGURED);
        }

        SystemNotificationMessage message = new SystemNotificationMessage(
                recipient, request.title(), request.content());
        NotificationPluginInstanceView view = viewOf(instance);
        return dispatch(instance, () -> systemPlugin.send(view, message));
    }

    /** 按实例标识发送用户通知：管理面测试发送允许使用禁用实例。 */
    private NotificationSendResult doSendUserToInstance(String notificationPluginInstanceId,
                                                        UserNotificationMessage message) {
        requireInstanceId(notificationPluginInstanceId);
        requireUserMessage(message);
        NotificationPluginInstanceBo instance = loadInstance(notificationPluginInstanceId);
        NotificationPlugin plugin = requirePlugin(instance.getNotificationPluginId());
        if (!(plugin instanceof UserNotificationPlugin userPlugin)) {
            throw new BusinessException(NotificationSourceErrors.NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED);
        }
        NotificationPluginInstanceView view = viewOf(instance);
        return dispatch(instance, () -> userPlugin.send(view, message));
    }

    /** 按实例标识发送系统通知：管理面测试发送允许使用禁用实例，并允许覆盖测试收件人。 */
    private NotificationSendResult doSendSystemToInstance(String notificationPluginInstanceId,
                                                          SystemNotificationMessage message) {
        requireInstanceId(notificationPluginInstanceId);
        requireSystemMessage(message);
        NotificationPluginInstanceBo instance = loadInstance(notificationPluginInstanceId);
        NotificationPlugin plugin = requirePlugin(instance.getNotificationPluginId());
        if (!(plugin instanceof SystemNotificationPlugin systemPlugin)) {
            throw new BusinessException(NotificationSourceErrors.NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED);
        }
        if (systemPlugin.requiresSystemRecipient() && isBlank(message.recipient())) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "message.recipient: REQUIRED");
        }
        NotificationPluginInstanceView view = viewOf(instance);
        return dispatch(instance, () -> systemPlugin.send(view, message));
    }

    /** 调用插件发送并统一映射异常；日志不记录收件人、正文或配置内容。 */
    private NotificationSendResult dispatch(NotificationPluginInstanceBo instance, Runnable sendAction) {
        try {
            sendAction.run();
            return new NotificationSendResult(
                    instance.getNotificationPluginId(), instance.getNotificationPluginInstanceId());
        } catch (NotificationPluginException e) {
            log.warn("Notification plugin error: plugin={}, instance={}, code={}, exception={}",
                    instance.getNotificationPluginId(),
                    instance.getNotificationPluginInstanceId(),
                    e.getCode(),
                    e.getClass().getSimpleName());
            throw e;
        } catch (RuntimeException e) {
            // 未预期异常统一归一为发送失败；不记录异常消息，避免提供方原始错误进入日志。
            log.warn("Notification send failed: plugin={}, instance={}, code={}, exception={}",
                    instance.getNotificationPluginId(),
                    instance.getNotificationPluginInstanceId(),
                    NotificationPluginErrors.SEND_FAILED.code(),
                    e.getClass().getSimpleName());
            throw NotificationPluginException.sendFailed(NotificationPluginErrors.SEND_FAILED);
        }
    }

    private String resolvePluginId(String requestedPluginId, Optional<String> defaultPluginId) {
        if (requestedPluginId != null && !requestedPluginId.isBlank()) {
            return requestedPluginId;
        }
        return defaultPluginId.orElseThrow(
                () -> new BusinessException(NotificationSourceErrors.NOTIFICATION_DEFAULT_NOT_CONFIGURED));
    }

    private NotificationPlugin requirePlugin(String pluginId) {
        return pluginRegistry.findByNotificationPluginId(pluginId)
                .orElseThrow(() -> new BusinessException(NotificationSourceErrors.NOTIFICATION_PLUGIN_NOT_FOUND));
    }

    private NotificationPluginInstanceBo enabledInstance(String pluginId) {
        return instanceRepository.findEnabledByPluginId(pluginId)
                .orElseThrow(() -> new BusinessException(NotificationSourceErrors.NOTIFICATION_SOURCE_NOT_ENABLED));
    }

    private NotificationPluginInstanceBo loadInstance(String notificationPluginInstanceId) {
        return instanceRepository.findByInstanceIdIncludingDisabled(notificationPluginInstanceId)
                .orElseThrow(() -> new BusinessException(NotificationSourceErrors.NOTIFICATION_SOURCE_NOT_FOUND));
    }

    private NotificationPluginInstanceView viewOf(NotificationPluginInstanceBo instance) {
        return new NotificationPluginInstanceView(
                instance.getNotificationPluginInstanceId(),
                instance.getNotificationPluginId(),
                instance.getName(),
                instance.getNotificationPluginAttributes());
    }

    /** 宿主通用校验：用户通知要求消息、收件人和正文非空；格式由插件校验。 */
    private void requireUserMessage(UserNotificationMessage message) {
        if (message == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "message: REQUIRED");
        }
        if (isBlank(message.recipient())) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "message.recipient: REQUIRED");
        }
        if (isBlank(message.content())) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "message.content: REQUIRED");
        }
    }

    /** 宿主通用校验：系统通知要求消息、标题和正文非空；收件人由设置或测试请求提供。 */
    private void requireSystemMessage(SystemNotificationMessage message) {
        if (message == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "message: REQUIRED");
        }
        requireSystemContent(message.title(), message.content());
    }

    private void requireSystemContent(String title, String content) {
        if (isBlank(title)) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "message.title: REQUIRED");
        }
        if (isBlank(content)) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "message.content: REQUIRED");
        }
    }

    private void requireInstanceId(String notificationPluginInstanceId) {
        if (isBlank(notificationPluginInstanceId)) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS,
                    "notificationPluginInstanceId: REQUIRED");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
