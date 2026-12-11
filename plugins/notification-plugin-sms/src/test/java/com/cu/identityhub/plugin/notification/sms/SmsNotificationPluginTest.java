package com.cu.identityhub.plugin.notification.sms;

import com.cu.identityhub.plugin.notification.core.model.NotificationPluginErrors;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginInstanceView;
import com.cu.identityhub.plugin.notification.core.model.UserNotificationMessage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证短信插件的 provider 选择、手机号规范化和发送委托。
 *
 * @author kewen
 * @since 2026-12-07
 */
class SmsNotificationPluginTest {

    @Test
    void normalizesPhoneAndDelegatesToMockSender() {
        CapturingSender sender = new CapturingSender("mock");
        SmsNotificationPlugin plugin = new SmsNotificationPlugin(List.of(sender), new PhoneNumberNormalizer());

        plugin.send(instance("{\"provider\":\"mock\"}"),
                new UserNotificationMessage("+86 138 0000 0000", null, "Body"));

        assertThat(sender.phone).isEqualTo("13800000000");
        assertThat(sender.content).isEqualTo("Body");
    }

    @Test
    void rejectsInvalidPhoneWithoutCallingSender() {
        CapturingSender sender = new CapturingSender("mock");
        SmsNotificationPlugin plugin = new SmsNotificationPlugin(List.of(sender), new PhoneNumberNormalizer());

        assertThatThrownBy(() -> plugin.send(instance("{\"provider\":\"mock\"}"),
                new UserNotificationMessage("12345", null, "Body")))
                .isInstanceOf(NotificationPluginException.class)
                .extracting(e -> ((NotificationPluginException) e).getCode())
                .isEqualTo(NotificationPluginErrors.INVALID_RECIPIENT.code());
        assertThat(sender.phone).isNull();
    }

    @Test
    void rejectsUnsupportedProviderConfig() {
        CapturingSender sender = new CapturingSender("mock");
        SmsNotificationPlugin plugin = new SmsNotificationPlugin(List.of(sender), new PhoneNumberNormalizer());

        assertThatThrownBy(() -> plugin.send(instance("{\"provider\":\"aliyun\"}"),
                new UserNotificationMessage("13800000000", null, "Body")))
                .isInstanceOf(NotificationPluginException.class)
                .extracting(e -> ((NotificationPluginException) e).getCode())
                .isEqualTo(NotificationPluginErrors.INVALID_CONFIG.code());
        assertThat(sender.phone).isNull();
    }

    @Test
    void rejectsProviderWithoutSenderImplementation() {
        SmsNotificationPlugin plugin = new SmsNotificationPlugin(
                List.of(new CapturingSender("other")), new PhoneNumberNormalizer());

        assertThatThrownBy(() -> plugin.send(instance("{\"provider\":\"mock\"}"),
                new UserNotificationMessage("13800000000", null, "Body")))
                .isInstanceOf(NotificationPluginException.class)
                .extracting(e -> ((NotificationPluginException) e).getCode())
                .isEqualTo(NotificationPluginErrors.INVALID_CONFIG.code());
    }

    @Test
    void exposesPluginMetadata() {
        SmsNotificationPlugin plugin = new SmsNotificationPlugin(
                List.of(new CapturingSender("mock")), new PhoneNumberNormalizer());

        assertThat(plugin.notificationPluginId()).isEqualTo("system_notify_sms");
        assertThat(plugin.displayName()).isEqualTo("SMS");
    }

    private NotificationPluginInstanceView instance(String attributes) {
        return new NotificationPluginInstanceView(
                "sms-mock", "system_notify_sms", "SMS Mock", attributes);
    }

    /** 记录最后一次发送的手机号和正文。 */
    private static final class CapturingSender implements SmsProviderSender {

        private final String provider;

        private String phone;

        private String content;

        private CapturingSender(String provider) {
            this.provider = provider;
        }

        @Override
        public String provider() {
            return provider;
        }

        @Override
        public void send(SmsNotificationConfig config, String phone, String content) {
            this.phone = phone;
            this.content = content;
        }
    }
}
