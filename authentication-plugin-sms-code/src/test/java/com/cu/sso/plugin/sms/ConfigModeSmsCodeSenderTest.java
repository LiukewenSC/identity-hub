package com.cu.sso.plugin.sms;

import com.cu.sso.plugin.core.exception.AuthenticationException;
import com.cu.sso.plugin.core.exception.AuthenticationPluginErrors;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证短信发送模式路由：own 使用 mock，notification 使用桥接端口，桥接缺失时 fail-closed。
 *
 * @author kewen
 * @since 2026-12-09
 */
class ConfigModeSmsCodeSenderTest {

    private final CapturingOwnSender ownSender = new CapturingOwnSender();

    private final CapturingNotificationSender notificationSender = new CapturingNotificationSender();

    @Test
    void ownModeUsesOwnSender() {
        new ConfigModeSmsCodeSender(ownSender, notificationSender)
                .send(ownConfig(), message());

        assertThat(ownSender.message).isEqualTo(message());
        assertThat(notificationSender.message).isNull();
    }

    @Test
    void notificationModeUsesNotificationSender() {
        new ConfigModeSmsCodeSender(ownSender, notificationSender)
                .send(notificationConfig(), message());

        assertThat(notificationSender.message).isEqualTo(message());
        assertThat(ownSender.message).isNull();
    }

    @Test
    void notificationModeWithoutBridgeFailsClosed() {
        assertThatThrownBy(() -> new ConfigModeSmsCodeSender(ownSender, null)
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

        assertThatThrownBy(() -> new ConfigModeSmsCodeSender(ownSender, failing)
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
