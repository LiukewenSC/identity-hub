package com.cu.identityhub.plugin.authentication.smscode;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证短信发送模式路由：own 使用 mock，notification 使用桥接端口，桥接缺失时 fail-closed。
 *
 * @author kewen
 * @since 2026-12-09
 */
class DelegateSmsCodeSenderTest {

    private final CapturingOwnSender ownSender = new CapturingOwnSender();

    private final CapturingNotificationSender notificationSender = new CapturingNotificationSender();

    @Test
    void ownModeUsesOwnSender() {
        new DelegateSmsCodeSender(ownSender, notificationSender)
                .send(ownConfig(), message());

        assertThat(ownSender.message).isEqualTo(message());
        assertThat(notificationSender.message).isNull();
    }

    @Test
    void notificationModeUsesNotificationSender() {
        new DelegateSmsCodeSender(ownSender, notificationSender)
                .send(notificationConfig(), message());

        assertThat(notificationSender.message).isEqualTo(message());
        assertThat(ownSender.message).isNull();
    }

    @Test
    void notificationModeWithoutBridgeFailsClosed() {
        assertThatThrownBy(() -> new DelegateSmsCodeSender(ownSender, null)
                .send(notificationConfig(), message()))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo(AuthenticationPluginErrors.NOTIFICATION_CHANNEL_NOT_CONFIGURED.code()));
        assertThat(ownSender.message).isNull();
    }

    @Test
    void notificationSenderFailurePropagates() {
        SmsCodeNotificationSender failing = ignored -> {
            throw AuthenticationException.channelFailure(AuthenticationPluginErrors.SMS_SEND_FAILED);
        };

        assertThatThrownBy(() -> new DelegateSmsCodeSender(ownSender, failing)
                .send(notificationConfig(), message()))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo(AuthenticationPluginErrors.SMS_SEND_FAILED.code()));
    }

    private SmsCodePluginConfig ownConfig() {
        return SmsCodePluginConfig.fromJson("""
                {"provider":"mock"}
                """);
    }

    private SmsCodePluginConfig notificationConfig() {
        return SmsCodePluginConfig.fromJson("""
                {"deliveryMode":"notification","messageTemplate":"Code {code}"}
                """);
    }

    private SmsCodeMessage message() {
        return new SmsCodeMessage("13800000001", "123456", 2000, "trace-1", "Code 123456");
    }

    private static final class CapturingOwnSender implements SmsCodeSender {

        private SmsCodeMessage message;

        @Override
        public void send(SmsCodePluginConfig config, SmsCodeMessage message) {
            this.message = message;
        }
    }

    private static final class CapturingNotificationSender implements SmsCodeNotificationSender {

        private SmsCodeMessage message;

        @Override
        public void send(SmsCodeMessage message) {
            this.message = message;
        }
    }
}
