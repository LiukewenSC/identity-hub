package com.cu.identityhub.plugin.authentication.smscode;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证发送通道与验证码参数解析：必填 provider、默认值、限额范围与模板占位符。
 *
 * @author kewen
 * @since 2026-12-07
 */
class SmsCodePluginConfigTest {

    @Test
    void parsesMockProviderWithDefaults() {
        SmsCodePluginConfig config = SmsCodePluginConfig.fromJson("""
                {"provider":"mock"}
                """);

        assertThat(config.getDeliveryMode()).isEqualTo(SmsCodePluginConfig.DeliveryMode.OWN);
        assertThat(config.isNotificationMode()).isFalse();
        assertThat(config.getProvider()).isEqualTo("mock");
        assertThat(config.getPhoneRegion()).isEqualTo("CN");
        assertThat(config.getCodeLength()).isEqualTo(6);
        assertThat(config.getCodeTtlSeconds()).isEqualTo(300);
        assertThat(config.getResendIntervalSeconds()).isEqualTo(60);
        assertThat(config.getPhoneResendIntervalSeconds()).isEqualTo(60);
        assertThat(config.getMaxPerPhonePerDay()).isEqualTo(5);
        assertThat(config.getDailySendLimit()).isEqualTo(50);
        assertThat(config.getMaxAttempts()).isEqualTo(5);
        assertThat(config.getMessageTemplate()).contains("{code}");
    }

    @Test
    void parsesOverrides() {
        SmsCodePluginConfig config = SmsCodePluginConfig.fromJson("""
                {
                  "provider":"mock",
                  "phoneRegion":"CN",
                  "codeLength":8,
                  "codeTtlSeconds":120,
                  "resendIntervalSeconds":30,
                  "phoneResendIntervalSeconds":45,
                  "maxPerPhonePerDay":2,
                  "dailySendLimit":10,
                  "maxAttempts":3,
                  "messageTemplate":"Code {code}, expires in {minutes} minutes"
                }
                """);

        assertThat(config.getCodeLength()).isEqualTo(8);
        assertThat(config.getCodeTtlSeconds()).isEqualTo(120);
        assertThat(config.getResendIntervalSeconds()).isEqualTo(30);
        assertThat(config.getPhoneResendIntervalSeconds()).isEqualTo(45);
        assertThat(config.getMaxPerPhonePerDay()).isEqualTo(2);
        assertThat(config.getDailySendLimit()).isEqualTo(10);
        assertThat(config.getMaxAttempts()).isEqualTo(3);
        assertThat(config.renderMessage("12345678"))
                .isEqualTo("Code 12345678, expires in 2 minutes");
    }

    @Test
    void parsesNotificationModeWithoutProvider() {
        SmsCodePluginConfig config = SmsCodePluginConfig.fromJson("""
                {
                  "deliveryMode": "notification",
                  "phoneRegion": "CN",
                  "codeLength": 8,
                  "messageTemplate": "Code {code}, expires in {minutes} minutes"
                }
                """);

        assertThat(config.getDeliveryMode()).isEqualTo(SmsCodePluginConfig.DeliveryMode.NOTIFICATION);
        assertThat(config.isNotificationMode()).isTrue();
        assertThat(config.getProvider()).isEmpty();
        assertThat(config.getPhoneRegion()).isEqualTo("CN");
        assertThat(config.getCodeLength()).isEqualTo(8);
        assertThat(config.renderMessage("12345678"))
                .isEqualTo("Code 12345678, expires in 5 minutes");
    }

    @Test
    void rejectsUnknownDeliveryMode() {
        assertInvalid("""
                {"deliveryMode":"legacy","provider":"mock"}
                """);
    }

    @Test
    void rejectsMissingProvider() {
        assertInvalid("""
                {"phoneRegion":"CN"}
                """);
    }

    @Test
    void rejectsUnknownProvider() {
        assertInvalid("""
                {"provider":"textbee"}
                """);
    }

    @Test
    void rejectsUnsupportedRegion() {
        assertInvalid("""
                {"provider":"mock","phoneRegion":"US"}
                """);
    }

    @Test
    void rejectsTemplateWithoutCodePlaceholder() {
        assertInvalid("""
                {"provider":"mock","messageTemplate":"Your code is missing"}
                """);
    }

    @Test
    void rejectsOutOfRangeValues() {
        assertInvalid("""
                {"provider":"mock","codeLength":3}
                """);
        assertInvalid("""
                {"provider":"mock","maxPerPhonePerDay":0}
                """);
        assertInvalid("""
                {"provider":"mock","dailySendLimit":1001}
                """);
        assertInvalid("""
                {"provider":"mock","maxAttempts":11}
                """);
    }

    @Test
    void rejectsMalformedJson() {
        assertInvalid("{not-json");
    }

    private void assertInvalid(String json) {
        assertThatThrownBy(() -> SmsCodePluginConfig.fromJson(json))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo("INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG"));
    }
}
