package com.cu.identityhub.plugin.notification.sms;

import com.cu.identityhub.plugin.notification.core.model.NotificationPluginErrors;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证短信通知实例 provider、区域和默认配置解析。
 *
 * @author kewen
 * @since 2026-12-07
 */
class SmsNotificationConfigTest {

    @Test
    void parsesMockConfigWithDefaultRegion() {
        SmsNotificationConfig config = SmsNotificationConfig.fromJson("""
                {"provider":"mock"}
                """);

        assertThat(config.getProvider()).isEqualTo("mock");
        assertThat(config.getPhoneRegion()).isEqualTo("CN");
    }

    @Test
    void rejectsUnsupportedProvider() {
        assertInvalid("""
                {"provider":"aliyun"}
                """);
    }

    @Test
    void rejectsUnsupportedRegion() {
        assertInvalid("""
                {"provider":"mock","phoneRegion":"US"}
                """);
    }

    @Test
    void rejectsMissingProvider() {
        assertInvalid("""
                {"phoneRegion":"CN"}
                """);
    }

    private void assertInvalid(String json) {
        assertThatThrownBy(() -> SmsNotificationConfig.fromJson(json))
                .isInstanceOf(NotificationPluginException.class)
                .extracting(e -> ((NotificationPluginException) e).getCode())
                .isEqualTo(NotificationPluginErrors.INVALID_CONFIG.code());
    }
}
