package com.cu.identityhub.plugin.notification.email;

import com.cu.identityhub.plugin.notification.core.SystemNotificationPlugin;
import com.cu.identityhub.plugin.notification.core.UserNotificationPlugin;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginErrors;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginInstanceView;
import com.cu.identityhub.plugin.notification.core.model.SystemNotificationMessage;
import com.cu.identityhub.plugin.notification.core.model.UserNotificationMessage;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证邮件插件的双能力声明、用户/系统收件人处理和发送委托。
 *
 * @author kewen
 * @since 2026-12-07
 */
class EmailNotificationPluginTest {

    private static final String CONFIG = """
            {"smtpHost":"smtp.example.com","smtpPort":587,
             "fromAddress":"noreply@example.com"}
            """;

    @Test
    void normalizesUserRecipientAndDelegatesToSender() {
        CapturingSender sender = new CapturingSender();
        EmailNotificationPlugin plugin = new EmailNotificationPlugin(sender);

        plugin.send(instance(), new UserNotificationMessage(" User@Example.com ", "Title", "Body"));

        assertThat(sender.message).isNotNull();
        assertThat(sender.message.recipient()).isEqualTo("user@example.com");
        assertThat(sender.message.title()).isEqualTo("Title");
        assertThat(sender.message.content()).isEqualTo("Body");
    }

    @Test
    void rejectsInvalidUserRecipientWithoutCallingSender() {
        CapturingSender sender = new CapturingSender();
        EmailNotificationPlugin plugin = new EmailNotificationPlugin(sender);

        assertThatThrownBy(() -> plugin.send(instance(),
                new UserNotificationMessage("not-an-email", "Title", "Body")))
                .isInstanceOf(NotificationPluginException.class)
                .extracting(e -> ((NotificationPluginException) e).getCode())
                .isEqualTo(NotificationPluginErrors.INVALID_RECIPIENT.code());
        assertThat(sender.message).isNull();
    }

    @Test
    void rejectsInvalidConfigWithoutCallingSender() {
        CapturingSender sender = new CapturingSender();
        EmailNotificationPlugin plugin = new EmailNotificationPlugin(sender);
        NotificationPluginInstanceView instance = new NotificationPluginInstanceView(
                "email-broken", "system_notify_email", "Broken", "{}");

        assertThatThrownBy(() -> plugin.send(instance,
                new UserNotificationMessage("user@example.com", "Title", "Body")))
                .isInstanceOf(NotificationPluginException.class)
                .extracting(e -> ((NotificationPluginException) e).getCode())
                .isEqualTo(NotificationPluginErrors.INVALID_CONFIG.code());
        assertThat(sender.message).isNull();
    }

    @Test
    void declaresBothNotificationCapabilities() {
        EmailNotificationPlugin plugin = new EmailNotificationPlugin(new CapturingSender());

        assertThat(plugin).isInstanceOf(UserNotificationPlugin.class);
        assertThat(plugin).isInstanceOf(SystemNotificationPlugin.class);
        assertThat(plugin.requiresSystemRecipient()).isTrue();
    }

    @Test
    void sendsSystemNotificationToConfiguredRecipient() {
        CapturingSender sender = new CapturingSender();
        EmailNotificationPlugin plugin = new EmailNotificationPlugin(sender);

        plugin.send(instance(), new SystemNotificationMessage(
                " Admin@Example.com ", "System Alert", "Body"));

        assertThat(sender.message).isNotNull();
        assertThat(sender.message.recipient()).isEqualTo("admin@example.com");
        assertThat(sender.message.title()).isEqualTo("System Alert");
        assertThat(sender.message.content()).isEqualTo("Body");
    }

    @Test
    void rejectsBlankSystemRecipientAsInvalidConfig() {
        CapturingSender sender = new CapturingSender();
        EmailNotificationPlugin plugin = new EmailNotificationPlugin(sender);

        assertThatThrownBy(() -> plugin.send(instance(),
                new SystemNotificationMessage(" ", "System Alert", "Body")))
                .isInstanceOf(NotificationPluginException.class)
                .extracting(e -> ((NotificationPluginException) e).getCode())
                .isEqualTo(NotificationPluginErrors.INVALID_CONFIG.code());
        assertThat(sender.message).isNull();
    }

    @Test
    void rejectsInvalidSystemRecipientWithoutCallingSender() {
        CapturingSender sender = new CapturingSender();
        EmailNotificationPlugin plugin = new EmailNotificationPlugin(sender);

        assertThatThrownBy(() -> plugin.send(instance(),
                new SystemNotificationMessage("not-an-email", "System Alert", "Body")))
                .isInstanceOf(NotificationPluginException.class)
                .extracting(e -> ((NotificationPluginException) e).getCode())
                .isEqualTo(NotificationPluginErrors.INVALID_RECIPIENT.code());
        assertThat(sender.message).isNull();
    }

    private NotificationPluginInstanceView instance() {
        return new NotificationPluginInstanceView(
                "email-primary", "system_notify_email", "Email Primary", CONFIG);
    }

    /** 记录最后一次发送的测试发送器。 */
    private static final class CapturingSender implements EmailNotificationSender {

        private UserNotificationMessage message;

        @Override
        public void send(EmailNotificationConfig config, UserNotificationMessage message) {
            this.message = message;
        }
    }
}
