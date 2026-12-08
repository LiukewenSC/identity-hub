package com.cu.sso.notification.email;

import com.cu.sso.notification.core.NotificationPlugin;
import com.cu.sso.notification.core.model.NotificationErrorCode;
import com.cu.sso.notification.core.model.NotificationMessage;
import com.cu.sso.notification.core.model.NotificationPluginException;
import com.cu.sso.notification.core.model.NotificationPluginInstanceView;

import java.util.Locale;

/**
 * 邮件通知插件：解析实例 SMTP 配置、校验收件人邮箱，并把发送委托给 SMTP 发送器。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class EmailNotificationPlugin implements NotificationPlugin {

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
    public void send(NotificationPluginInstanceView instance, NotificationMessage message) {
        EmailNotificationConfig config = EmailNotificationConfig.fromJson(instance.getAttributes());
        String recipient = message.recipient() == null
                ? "" : message.recipient().trim().toLowerCase(Locale.ROOT);
        if (!EmailAddressValidator.isValid(recipient)) {
            throw new NotificationPluginException(NotificationErrorCode.INVALID_RECIPIENT);
        }
        sender.send(config, new NotificationMessage(recipient, message.title(), message.content()));
    }
}
