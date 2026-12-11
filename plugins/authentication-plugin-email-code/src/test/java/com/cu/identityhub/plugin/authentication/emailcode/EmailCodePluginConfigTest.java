package com.cu.identityhub.plugin.authentication.emailcode;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 SMTP 与验证码参数解析：必填字段、默认值、加密方式互斥与邮箱格式。
 *
 * @author kewen
 * @since 2026-12-07
 */
class EmailCodePluginConfigTest {

    @Test
    void parsesSslConfigWithDefaults() {
        EmailCodePluginConfig config = EmailCodePluginConfig.fromJson("""
                {
                  "smtpHost": "smtp.example.com",
                  "smtpPort": 465,
                  "smtpSsl": true,
                  "smtpUsername": "noreply@example.com",
                  "smtpPassword": "secret",
                  "fromAddress": "noreply@example.com"
                }
                """);

        assertThat(config.getDeliveryMode()).isEqualTo(EmailCodePluginConfig.DeliveryMode.OWN);
        assertThat(config.isNotificationMode()).isFalse();
        assertThat(config.getSmtpHost()).isEqualTo("smtp.example.com");
        assertThat(config.getSmtpPort()).isEqualTo(465);
        assertThat(config.isSmtpSsl()).isTrue();
        assertThat(config.isSmtpStarttls()).isFalse();
        assertThat(config.isSmtpAuthEnabled()).isTrue();
        assertThat(config.getFromName()).isEqualTo("Identity Hub");
        assertThat(config.getSubject()).isEqualTo("Identity Hub login code");
        assertThat(config.getCodeLength()).isEqualTo(6);
        assertThat(config.getCodeTtlSeconds()).isEqualTo(300);
        assertThat(config.getResendIntervalSeconds()).isEqualTo(60);
        assertThat(config.getMaxAttempts()).isEqualTo(5);
        assertThat(config.getSmtpTimeoutMillis()).isEqualTo(5000);
    }

    @Test
    void parsesStarttlsConfigWithoutAuth() {
        EmailCodePluginConfig config = EmailCodePluginConfig.fromJson("""
                {
                  "smtpHost": "localhost",
                  "smtpPort": 1025,
                  "smtpStarttls": true,
                  "fromAddress": "noreply@example.com",
                  "codeLength": 8,
                  "codeTtlSeconds": 120,
                  "resendIntervalSeconds": 30,
                  "maxAttempts": 3
                }
                """);

        assertThat(config.isSmtpSsl()).isFalse();
        assertThat(config.isSmtpStarttls()).isTrue();
        assertThat(config.isSmtpAuthEnabled()).isFalse();
        assertThat(config.getCodeLength()).isEqualTo(8);
        assertThat(config.getCodeTtlSeconds()).isEqualTo(120);
        assertThat(config.getResendIntervalSeconds()).isEqualTo(30);
        assertThat(config.getMaxAttempts()).isEqualTo(3);
    }

    @Test
    void parsesNotificationModeWithoutSmtpFields() {
        EmailCodePluginConfig config = EmailCodePluginConfig.fromJson("""
                {
                  "deliveryMode": "notification",
                  "subject": "Login code",
                  "codeLength": 8,
                  "codeTtlSeconds": 120,
                  "maxAttempts": 3
                }
                """);

        assertThat(config.getDeliveryMode()).isEqualTo(EmailCodePluginConfig.DeliveryMode.NOTIFICATION);
        assertThat(config.isNotificationMode()).isTrue();
        assertThat(config.getSmtpHost()).isEmpty();
        assertThat(config.getFromAddress()).isEmpty();
        assertThat(config.getSubject()).isEqualTo("Login code");
        assertThat(config.getCodeLength()).isEqualTo(8);
        assertThat(config.getCodeTtlSeconds()).isEqualTo(120);
        assertThat(config.getMaxAttempts()).isEqualTo(3);
    }

    @Test
    void rejectsUnknownDeliveryMode() {
        assertInvalid("""
                {"deliveryMode":"legacy","subject":"Login code"}
                """);
    }

    @Test
    void rejectsMissingSmtpHost() {
        assertInvalid("""
                {"smtpPort":587,"fromAddress":"noreply@example.com"}
                """);
    }

    @Test
    void rejectsInvalidPort() {
        assertInvalid("""
                {"smtpHost":"smtp.example.com","smtpPort":0,"fromAddress":"noreply@example.com"}
                """);
        assertInvalid("""
                {"smtpHost":"smtp.example.com","smtpPort":70000,"fromAddress":"noreply@example.com"}
                """);
    }

    @Test
    void rejectsSslAndStarttlsTogether() {
        assertInvalid("""
                {"smtpHost":"smtp.example.com","smtpPort":465,"smtpSsl":true,"smtpStarttls":true,
                 "fromAddress":"noreply@example.com"}
                """);
    }

    @Test
    void rejectsUsernameWithoutPassword() {
        assertInvalid("""
                {"smtpHost":"smtp.example.com","smtpPort":587,"smtpUsername":"noreply@example.com",
                 "fromAddress":"noreply@example.com"}
                """);
    }

    @Test
    void rejectsInvalidFromAddress() {
        assertInvalid("""
                {"smtpHost":"smtp.example.com","smtpPort":587,"fromAddress":"not-an-email"}
                """);
    }

    @Test
    void rejectsOutOfRangeCodeLength() {
        assertInvalid("""
                {"smtpHost":"smtp.example.com","smtpPort":587,"fromAddress":"noreply@example.com",
                 "codeLength":3}
                """);
    }

    @Test
    void rejectsMalformedJson() {
        assertInvalid("{not-json");
    }

    private void assertInvalid(String json) {
        assertThatThrownBy(() -> EmailCodePluginConfig.fromJson(json))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo("INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG"));
    }
}
