package com.cu.sso.server.notification;

import com.cu.sso.notification.core.NotificationPlugin;
import com.cu.sso.notification.core.NotificationPluginRegistry;
import com.cu.sso.notification.core.model.NotificationErrorCode;
import com.cu.sso.notification.core.model.NotificationMessage;
import com.cu.sso.notification.core.model.NotificationPluginException;
import com.cu.sso.notification.core.model.NotificationPluginInstanceView;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.ErrorCode;
import com.cu.sso.server.model.NotificationPluginInstance;
import com.cu.sso.server.repository.NotificationPluginInstanceRepository;
import com.cu.sso.server.repository.NotificationSettingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 通知发送编排：解析插件与启用实例、做宿主通用校验、调用插件并把契约错误映射为宿主错误。
 *
 * <p>通知发送涉及 SMTP / 短信等外部 I/O，因此发送过程强制在无事务上下文中执行，
 * 避免外部超时拖长调用方数据库事务。收件人格式、provider 配置等渠道语义由插件解释。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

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
    public NotificationService(NotificationPluginRegistry pluginRegistry,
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
     * 发送通知：插件标识为空时使用全局默认插件，否则使用指定插件的启用实例。
     *
     * @param request 通知请求
     * @return 实际使用的插件与实例
     */
    public NotificationSendResult send(NotificationRequest request) {
        return noTransactionTemplate.execute(status -> doSend(request));
    }

    /**
     * 按实例业务标识发送通知，允许使用禁用实例；用于管理面测试发送。
     *
     * @param notificationPluginInstanceId 实例业务标识
     * @param message                      待发送消息
     * @return 实际使用的插件与实例
     */
    public NotificationSendResult sendToInstance(String notificationPluginInstanceId, NotificationMessage message) {
        return noTransactionTemplate.execute(status -> doSendToInstance(notificationPluginInstanceId, message));
    }

    /**
     * 把插件契约错误映射为宿主错误码；管理面异常处理也复用它。
     *
     * @param errorCode 插件契约错误分类
     * @return 宿主错误码
     */
    public static ErrorCode resolveErrorCode(NotificationErrorCode errorCode) {
        return switch (errorCode) {
            case INVALID_CONFIG -> ErrorCode.INVALID_NOTIFICATION_SOURCE_CONFIG;
            case INVALID_RECIPIENT -> ErrorCode.INVALID_NOTIFICATION_RECIPIENT;
            case SEND_FAILED -> ErrorCode.NOTIFICATION_SEND_FAILED;
        };
    }

    /** 解析默认或指定插件，再调用插件发送。 */
    private NotificationSendResult doSend(NotificationRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.MISSING_PARAMS, "request body: REQUIRED");
        }
        requireMessage(request.message());

        String pluginId = request.notificationPluginId();
        if (pluginId == null || pluginId.isBlank()) {
            pluginId = settingRepository.findDefaultNotificationPluginId()
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_DEFAULT_NOT_CONFIGURED));
        }

        NotificationPlugin plugin = pluginRegistry.findByNotificationPluginId(pluginId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_PLUGIN_NOT_FOUND));
        NotificationPluginInstance instance = instanceRepository.findEnabledByPluginId(pluginId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_SOURCE_NOT_ENABLED));

        return send(plugin, instance, request.message());
    }

    /** 按实例标识发送：管理面测试发送允许使用禁用实例。 */
    private NotificationSendResult doSendToInstance(String notificationPluginInstanceId, NotificationMessage message) {
        if (notificationPluginInstanceId == null || notificationPluginInstanceId.isBlank()) {
            throw new BusinessException(ErrorCode.MISSING_PARAMS, "notificationPluginInstanceId: REQUIRED");
        }
        requireMessage(message);

        NotificationPluginInstance instance = instanceRepository
                .findByInstanceIdIncludingDisabled(notificationPluginInstanceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_SOURCE_NOT_FOUND));
        NotificationPlugin plugin = pluginRegistry.findByNotificationPluginId(instance.getNotificationPluginId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_PLUGIN_NOT_FOUND));

        return send(plugin, instance, message);
    }

    /** 调用插件发送并统一映射异常；日志不记录收件人、正文或配置内容。 */
    private NotificationSendResult send(NotificationPlugin plugin,
                                        NotificationPluginInstance instance,
                                        NotificationMessage message) {
        NotificationPluginInstanceView view = new NotificationPluginInstanceView(
                instance.getNotificationPluginInstanceId(),
                instance.getNotificationPluginId(),
                instance.getName(),
                instance.getNotificationPluginAttributes());
        try {
            plugin.send(view, message);
            return new NotificationSendResult(
                    instance.getNotificationPluginId(), instance.getNotificationPluginInstanceId());
        } catch (NotificationPluginException e) {
            ErrorCode mapped = resolveErrorCode(e.getErrorCode());
            log.warn("Notification plugin error: plugin={}, instance={}, code={}",
                    instance.getNotificationPluginId(),
                    instance.getNotificationPluginInstanceId(),
                    mapped.getCode());
            throw new BusinessException(mapped);
        } catch (RuntimeException e) {
            // 未预期异常统一归一为发送失败；不记录异常消息，避免提供方原始错误进入日志。
            log.warn("Notification send failed: plugin={}, instance={}, code={}",
                    instance.getNotificationPluginId(),
                    instance.getNotificationPluginInstanceId(),
                    ErrorCode.NOTIFICATION_SEND_FAILED.getCode());
            throw new BusinessException(ErrorCode.NOTIFICATION_SEND_FAILED);
        }
    }

    /** 宿主通用校验：消息存在且收件人、正文非空；格式由插件校验。 */
    private void requireMessage(NotificationMessage message) {
        if (message == null) {
            throw new BusinessException(ErrorCode.MISSING_PARAMS, "message: REQUIRED");
        }
        if (message.recipient() == null || message.recipient().isBlank()) {
            throw new BusinessException(ErrorCode.MISSING_PARAMS, "message.recipient: REQUIRED");
        }
        if (message.content() == null || message.content().isBlank()) {
            throw new BusinessException(ErrorCode.MISSING_PARAMS, "message.content: REQUIRED");
        }
    }
}
