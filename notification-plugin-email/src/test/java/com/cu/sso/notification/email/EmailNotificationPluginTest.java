package com.cu.sso.notification.email;

import com.cu.sso.notification.core.model.NotificationErrorCode;
import com.cu.sso.notification.core.model.NotificationMessage;
import com.cu.sso.notification.core.model.NotificationPluginException;
import com.cu.sso.notification.core.model.NotificationPluginInstanceView;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证邮件插件的收件人规范化、非法收件人拒绝和发送委托。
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
    void normalizesRecipientAndDelegatesToSender() {
        CapturingSender sender = new CapturingSender();
        EmailNotificationPlugin plugin = new EmailNotificationPlugin(sender);

        plugin.send(instance(), new NotificationMessage(" User@Example.com ", "Title", "Body"));

        assertThat(sender.message).isNotNull();
        assertThat(sender.message.recipient()).isEqualTo("user@example.com");
        assertThat(sender.message.title()).isEqualTo("Title");
        assertThat(sender.message.content()).isEqualTo("Body");
    }

    @Test
    void rejectsInvalidRecipientWithoutCallingSender() {
        CapturingSender sender = new CapturingSender();
        EmailNotificationPlugin plugin = new EmailNotificationPlugin(sender);

        assertThatThrownBy(() -> plugin.send(instance(),
                new NotificationMessage("not-an-email", "Title", "Body")))
                .isInstanceOf(NotificationPluginException.class)
                .extracting(e -> ((NotificationPluginException) e).getErrorCode())
                .isEqualTo(NotificationErrorCode.INVALID_RECIPIENT);
        assertThat(sender.message).isNull();
    }

    @Test
    void rejectsInvalidConfigWithoutCallingSender() {
        CapturingSender sender = new CapturingSender();
        EmailNotificationPlugin plugin = new EmailNotificationPlugin(sender);
        NotificationPluginInstanceView instance = new NotificationPluginInstanceView(
                "email-broken", "system_notify_email", "Broken", "{}");

        assertThatThrownBy(() -> plugin.send(instance,
                new NotificationMessage("user@example.com", "Title", "Body")))
                .isInstanceOf(NotificationPluginException.class)
                .extracting(e -> ((NotificationPluginException) e).getErrorCode())
                .isEqualTo(NotificationErrorCode.INVALID_CONFIG);
        assertThat(sender.message).isNull();
    }

    private NotificationPluginInstanceView instance() {
        return new NotificationPluginInstanceView(
                "email-primary", "system_notify_email", "Email Primary", CONFIG);
    }

    /** 记录最后一次发送的测试发送器。 */
    private static final class CapturingSender implements EmailNotificationSender {

        private NotificationMessage message;

        @Override
        public void send(EmailNotificationConfig config, NotificationMessage message) {
            this.message = message;
        }
    }
}
