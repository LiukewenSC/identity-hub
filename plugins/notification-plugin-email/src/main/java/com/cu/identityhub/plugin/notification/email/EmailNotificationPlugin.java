package com.cu.identityhub.plugin.notification.email;

import com.cu.identityhub.plugin.notification.core.SystemNotificationPlugin;
import com.cu.identityhub.plugin.notification.core.UserNotificationPlugin;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginErrors;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginInstanceView;
import com.cu.identityhub.plugin.notification.core.model.SystemNotificationMessage;
import com.cu.identityhub.plugin.notification.core.model.UserNotificationMessage;

import java.util.Locale;

/**
 * 邮件通知插件：解析实例 SMTP 配置、校验收件人邮箱，并把发送委托给 SMTP 发送器。
 *
 * <p>插件同时实现用户通知和系统通知能力：用户通知的收件人来自调用方，
 * 系统通知的收件人来自宿主的系统通知默认设置。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public class EmailNotificationPlugin implements UserNotificationPlugin, SystemNotificationPlugin {

    private static final String PLUGIN_ID = "system_notify_email";

    private final EmailNotificationSender sender;

    public EmailNotificationPlugin(EmailNotificationSender sender) {
        this.sender = sender;
    }

    @Override
    public String notificationPluginId() {
        return PLUGIN_ID;
    }

    @Override
    public String displayName() {
        return "Email";
    }

    @Override
    public boolean requiresSystemRecipient() {
        return true;
    }

    @Override
    public void send(NotificationPluginInstanceView instance, UserNotificationMessage message) {
        EmailNotificationConfig config = EmailNotificationConfig.fromJson(instance.attributes());
        String recipient = normalizeRecipient(message.recipient());
        if (!EmailAddressValidator.isValid(recipient)) {
            throw NotificationPluginException.invalidRecipient(NotificationPluginErrors.INVALID_RECIPIENT);
        }
        sender.send(config, new UserNotificationMessage(
                recipient, message.title(), message.content()));
    }

    @Override
    public void send(NotificationPluginInstanceView instance, SystemNotificationMessage message) {
        EmailNotificationConfig config = EmailNotificationConfig.fromJson(instance.attributes());
        String recipient = normalizeRecipient(message.recipient());
        // 系统通知的收件人来自管理员设置，缺失属于配置问题而不是调用方参数问题。
        if (recipient.isBlank()) {
            throw NotificationPluginException.invalidConfig(NotificationPluginErrors.INVALID_CONFIG);
        }
        if (!EmailAddressValidator.isValid(recipient)) {
            throw NotificationPluginException.invalidRecipient(NotificationPluginErrors.INVALID_RECIPIENT);
        }
        sender.send(config, new UserNotificationMessage(
                recipient, message.title(), message.content()));
    }

    private String normalizeRecipient(String recipient) {
        return recipient == null ? "" : recipient.trim().toLowerCase(Locale.ROOT);
    }
}
