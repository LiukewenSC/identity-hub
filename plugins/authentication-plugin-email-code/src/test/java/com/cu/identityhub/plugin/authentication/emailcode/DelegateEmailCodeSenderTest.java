package com.cu.identityhub.plugin.authentication.emailcode;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证邮件发送模式路由：own 使用 SMTP，notification 使用桥接端口，桥接缺失时 fail-closed。
 *
 * @author kewen
 * @since 2026-12-09
 */
class DelegateEmailCodeSenderTest {

    private final CapturingOwnSender ownSender = new CapturingOwnSender();

    private final CapturingNotificationSender notificationSender = new CapturingNotificationSender();

    @Test
    void ownModeUsesOwnSender() {
        new DelegateEmailCodeSender(ownSender, notificationSender)
                .send(ownConfig(), message());

        assertThat(ownSender.message).isEqualTo(message());
        assertThat(notificationSender.message).isNull();
    }

    @Test
    void notificationModeUsesNotificationSender() {
        new DelegateEmailCodeSender(ownSender, notificationSender)
                .send(notificationConfig(), message());

        assertThat(notificationSender.message).isEqualTo(message());
        assertThat(ownSender.message).isNull();
    }

    @Test
    void notificationModeWithoutBridgeFailsClosed() {
        assertThatThrownBy(() -> new DelegateEmailCodeSender(ownSender, null)
                .send(notificationConfig(), message()))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo(AuthenticationPluginErrors.NOTIFICATION_CHANNEL_NOT_CONFIGURED.code()));
        assertThat(ownSender.message).isNull();
    }

    @Test
    void notificationSenderFailurePropagates() {
        EmailCodeNotificationSender failing = ignored -> {
            throw AuthenticationException.channelFailure(AuthenticationPluginErrors.EMAIL_SEND_FAILED);
        };

        assertThatThrownBy(() -> new DelegateEmailCodeSender(ownSender, failing)
                .send(notificationConfig(), message()))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo(AuthenticationPluginErrors.EMAIL_SEND_FAILED.code()));
    }

    private EmailCodePluginConfig ownConfig() {
        return EmailCodePluginConfig.fromJson("""
                {
                  "deliveryMode": "own",
                  "smtpHost": "localhost",
                  "smtpPort": 1025,
                  "smtpStarttls": false,
                  "fromAddress": "noreply@example.com"
                }
                """);
    }

    private EmailCodePluginConfig notificationConfig() {
        return EmailCodePluginConfig.fromJson("""
                {
                  "deliveryMode": "notification",
                  "subject": "Login code"
                }
                """);
    }

    private EmailCodeMessage message() {
        return new EmailCodeMessage("user@example.com", "Login code", "123456");
    }

    private static final class CapturingOwnSender implements EmailCodeSender {

        private EmailCodeMessage message;

        @Override
        public void send(EmailCodePluginConfig config, EmailCodeMessage message) {
            this.message = message;
        }
    }

    private static final class CapturingNotificationSender implements EmailCodeNotificationSender {

        private EmailCodeMessage message;

        @Override
        public void send(EmailCodeMessage message) {
            this.message = message;
        }
    }
}
