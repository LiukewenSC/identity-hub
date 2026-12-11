package com.cu.identityhub.plugin.notification.sms;

import com.cu.identityhub.plugin.notification.core.model.NotificationPluginErrors;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证中国大陆手机号的清洗、国家码前缀和号段校验。
 *
 * @author kewen
 * @since 2026-12-07
 */
class PhoneNumberNormalizerTest {

    private final PhoneNumberNormalizer normalizer = new PhoneNumberNormalizer();

    @Test
    void stripsSpacesHyphensAndParentheses() {
        assertThat(normalizer.normalize("138 0000 0000", "CN")).isEqualTo("13800000000");
        assertThat(normalizer.normalize("(138)-0000-0000", "CN")).isEqualTo("13800000000");
    }

    @Test
    void stripsCountryCodePrefix() {
        assertThat(normalizer.normalize("+86 138 0000 0000", "CN")).isEqualTo("13800000000");
        assertThat(normalizer.normalize("0086 13800000000", "CN")).isEqualTo("13800000000");
        assertThat(normalizer.normalize("8613800000000", "CN")).isEqualTo("13800000000");
    }

    @Test
    void rejectsInvalidPhone() {
        assertInvalid("12345");
        assertInvalid("12800000000");
        assertInvalid("1380000000a");
    }

    @Test
    void rejectsUnsupportedRegion() {
        assertThatThrownBy(() -> normalizer.normalize("13800000000", "US"))
                .isInstanceOf(NotificationPluginException.class)
                .extracting(e -> ((NotificationPluginException) e).getCode())
                .isEqualTo(NotificationPluginErrors.INVALID_RECIPIENT.code());
    }

    private void assertInvalid(String phone) {
        assertThatThrownBy(() -> normalizer.normalize(phone, "CN"))
                .isInstanceOf(NotificationPluginException.class)
                .extracting(e -> ((NotificationPluginException) e).getCode())
                .isEqualTo(NotificationPluginErrors.INVALID_RECIPIENT.code());
    }
}
