package com.cu.identityhub.kernel.authentication.bridge;

import com.cu.identityhub.core.exception.ErrorDefinition;
import com.cu.identityhub.plugin.notification.core.NotificationPlugin;
import com.cu.identityhub.plugin.notification.core.NotificationPluginRegistry;
import com.cu.identityhub.plugin.notification.core.UserNotificationPlugin;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginInstanceView;
import com.cu.identityhub.plugin.notification.core.model.UserNotificationMessage;
import com.cu.identityhub.host.notification.service.NotificationInstanceResolver;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import com.cu.identityhub.plugin.authentication.emailcode.EmailCodeMessage;
import com.cu.identityhub.plugin.authentication.emailcode.EmailCodeNotificationSender;
import com.cu.identityhub.plugin.authentication.smscode.SmsCodeMessage;
import com.cu.identityhub.plugin.authentication.smscode.SmsCodeNotificationSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

/**
 * 认证验证码统一通知桥接：同时实现邮箱和短信认证插件的通知发送端口。
 *
 * <p>桥接按渠道插件标识从通知运行时解析当前启用实例，通过通知插件注册表找到
 * {@link UserNotificationPlugin} 并直接发送。它不依赖具体通知插件实现，也不依赖
 * {@code sso-server}；宿主 {@code NotificationService} 继续负责内部默认/系统通知编排。</p>
 *
 * <p>本桥接必须从非事务发送路径调用；当前认证验证码发送编排已保证发送阶段无事务。</p>
 *
 * @author kewen
 * @since 2026-12-10
 */
public class AuthenticationNotificationBridge
        implements EmailCodeNotificationSender, SmsCodeNotificationSender {

    private static final Logger log = LoggerFactory.getLogger(AuthenticationNotificationBridge.class);

    private static final String EMAIL_PLUGIN_ID = "system_notify_email";

    private static final String SMS_PLUGIN_ID = "system_notify_sms";

    private final NotificationInstanceResolver resolver;

    private final NotificationPluginRegistry registry;

    /**
     * 构造统一桥接。
     *
     * @param resolver 通知源启用实例解析器
     * @param registry 通知插件注册表
     */
    public AuthenticationNotificationBridge(NotificationInstanceResolver resolver,
                                            NotificationPluginRegistry registry) {
        this.resolver = resolver;
        this.registry = registry;
    }

    @Override
    public void send(EmailCodeMessage message) {
        sendUser(EMAIL_PLUGIN_ID, message.to(), message.subject(), message.body(),
                AuthenticationPluginErrors.INVALID_EMAIL_ADDRESS,
                AuthenticationPluginErrors.EMAIL_SEND_FAILED);
    }

    @Override
    public void send(SmsCodeMessage message) {
        sendUser(SMS_PLUGIN_ID, message.phone(), null, message.body(),
                AuthenticationPluginErrors.INVALID_PHONE_NUMBER,
                AuthenticationPluginErrors.SMS_SEND_FAILED);
    }

    /** 解析启用实例、查找用户通知插件并发送；错误只映射为稳定的认证错误。 */
    private void sendUser(String pluginId, String recipient, String title, String content,
                          ErrorDefinition invalidRecipientError,
                          ErrorDefinition sendFailedError) {
        NotificationPluginInstanceView view = resolver.findEnabled(pluginId)
                .orElseThrow(() -> AuthenticationException.config(
                        AuthenticationPluginErrors.NOTIFICATION_CHANNEL_NOT_CONFIGURED));

        Optional<NotificationPlugin> plugin = registry.findByNotificationPluginId(pluginId);
        if (plugin.isEmpty() || !(plugin.get() instanceof UserNotificationPlugin userPlugin)) {
            throw AuthenticationException.config(
                    AuthenticationPluginErrors.NOTIFICATION_CHANNEL_NOT_CONFIGURED);
        }

        try {
            userPlugin.send(view, new UserNotificationMessage(recipient, title, content));
        } catch (NotificationPluginException e) {
            AuthenticationException mapped = map(e, invalidRecipientError, sendFailedError);
            log.warn("Notification bridge failed: plugin={}, instance={}, code={}, exception={}",
                    pluginId, view.notificationPluginInstanceId(), e.getCode(),
                    e.getClass().getSimpleName());
            throw mapped;
        } catch (RuntimeException e) {
            log.warn("Notification bridge failed: plugin={}, instance={}, code={}, exception={}",
                    pluginId, view.notificationPluginInstanceId(), sendFailedError.code(),
                    e.getClass().getSimpleName());
            throw AuthenticationException.channelFailure(sendFailedError);
        }
    }

    /** 通知业务失败按收件人/配置区分；服务端失败统一归为渠道发送失败。 */
    private AuthenticationException map(NotificationPluginException exception,
                                        ErrorDefinition invalidRecipientError,
                                        ErrorDefinition sendFailedError) {
        if (exception.getCategory().serverFault()) {
            return AuthenticationException.channelFailure(sendFailedError);
        }
        if ("INVALID_NOTIFICATION_RECIPIENT".equals(exception.getCode())) {
            return AuthenticationException.invalidRequest(invalidRecipientError);
        }
        return AuthenticationException.config(
                AuthenticationPluginErrors.NOTIFICATION_CHANNEL_NOT_CONFIGURED);
    }
}
