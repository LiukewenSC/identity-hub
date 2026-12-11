package com.cu.identityhub.plugin.notification.email;

import com.cu.identityhub.plugin.notification.core.model.NotificationPluginErrors;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证邮件通知实例配置的必填字段、认证配对、加密互斥和发件人校验。
 *
 * @author kewen
 * @since 2026-12-07
 */
class EmailNotificationConfigTest {

    @Test
    void parsesValidSslConfig() {
        EmailNotificationConfig config = EmailNotificationConfig.fromJson("""
                {"smtpHost":"smtp.example.com","smtpPort":465,"smtpSsl":true,
                 "smtpUsername":"noreply@example.com","smtpPassword":"secret",
                 "smtpTimeoutMillis":3000,"fromAddress":"noreply@example.com",
                 "fromName":"Identity Hub"}
                """);

        assertThat(config.getSmtpHost()).isEqualTo("smtp.example.com");
        assertThat(config.getSmtpPort()).isEqualTo(465);
        assertThat(config.isSmtpSsl()).isTrue();
        assertThat(config.isSmtpStarttls()).isFalse();
        assertThat(config.getSmtpUsername()).isEqualTo("noreply@example.com");
        assertThat(config.getSmtpPassword()).isEqualTo("secret");
        assertThat(config.getSmtpTimeoutMillis()).isEqualTo(3000);
        assertThat(config.getFromAddress()).isEqualTo("noreply@example.com");
        assertThat(config.getFromName()).isEqualTo("Identity Hub");
    }

    @Test
    void defaultsStarttlsWhenSslIsDisabled() {
        EmailNotificationConfig config = EmailNotificationConfig.fromJson("""
                {"smtpHost":"smtp.example.com","smtpPort":587,
                 "fromAddress":"noreply@example.com"}
                """);

        assertThat(config.isSmtpSsl()).isFalse();
        assertThat(config.isSmtpStarttls()).isTrue();
        assertThat(config.getSmtpTimeoutMillis()).isEqualTo(5000);
        assertThat(config.getFromName()).isEqualTo("Identity Hub");
    }

    @Test
    void rejectsUsernameWithoutPassword() {
        assertInvalid("""
                {"smtpHost":"smtp.example.com","smtpPort":587,
                 "smtpUsername":"noreply@example.com",
                 "fromAddress":"noreply@example.com"}
                """);
    }

    @Test
    void rejectsSslAndStarttlsTogether() {
        assertInvalid("""
                {"smtpHost":"smtp.example.com","smtpPort":465,"smtpSsl":true,
                 "smtpStarttls":true,"fromAddress":"noreply@example.com"}
                """);
    }

    @Test
    void rejectsMissingHost() {
        assertInvalid("""
                {"smtpPort":587,"fromAddress":"noreply@example.com"}
                """);
    }

    @Test
    void rejectsInvalidFromAddress() {
        assertInvalid("""
                {"smtpHost":"smtp.example.com","smtpPort":587,
                 "fromAddress":"not-an-email"}
                """);
    }

    private void assertInvalid(String json) {
        assertThatThrownBy(() -> EmailNotificationConfig.fromJson(json))
                .isInstanceOf(NotificationPluginException.class)
                .extracting(e -> ((NotificationPluginException) e).getCode())
                .isEqualTo(NotificationPluginErrors.INVALID_CONFIG.code());
    }
}
