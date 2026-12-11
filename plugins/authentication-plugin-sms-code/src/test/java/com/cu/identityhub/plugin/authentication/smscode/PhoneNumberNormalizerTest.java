package com.cu.identityhub.plugin.authentication.smscode;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证中国大陆手机号规范化与非法输入拒绝。
 *
 * @author kewen
 * @since 2026-12-07
 */
class PhoneNumberNormalizerTest {

    private final PhoneNumberNormalizer normalizer = new PhoneNumberNormalizer();

    @Test
    void normalizesCommonChineseFormats() {
        assertThat(normalizer.normalize("13900000003", "CN")).isEqualTo("13900000003");
        assertThat(normalizer.normalize("+86 139-0000-0003", "CN")).isEqualTo("13900000003");
        assertThat(normalizer.normalize("86 139 0000 0003", "CN")).isEqualTo("13900000003");
        assertThat(normalizer.normalize("0086 (139) 0000-0003", "CN")).isEqualTo("13900000003");
    }

    @Test
    void rejectsInvalidPhoneNumbers() {
        for (String raw : new String[]{null, "", "12345", "12800000000", "1390000000",
                "1390000000a", "+1 415 555 2671"}) {
            assertThat(normalizer.isValid(raw, "CN")).isFalse();
            assertThatThrownBy(() -> normalizer.normalize(raw, "CN"))
                    .isInstanceOf(AuthenticationException.class)
                    .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                            .isEqualTo("INVALID_PHONE_NUMBER"));
        }
    }

    @Test
    void rejectsUnsupportedRegion() {
        assertThat(normalizer.isValid("13900000003", "US")).isFalse();
    }
}
