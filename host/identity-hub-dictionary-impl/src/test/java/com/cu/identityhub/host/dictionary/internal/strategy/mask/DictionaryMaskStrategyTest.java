package com.cu.identityhub.host.dictionary.internal.strategy.mask;

import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;
import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import com.cu.identityhub.host.dictionary.DictionaryMaskStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.DictionaryMaskResolver;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.Order;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证内置脱敏规则输出、CUSTOM 配置校验、规则解析优先级、未注册规则拒绝与自定义策略扩展。
 *
 * @author kewen
 * @since 2026-12-31
 */
class DictionaryMaskStrategyTest {

    private final PhoneMaskStrategy phone = new PhoneMaskStrategy();
    private final EmailMaskStrategy email = new EmailMaskStrategy();
    private final NameMaskStrategy name = new NameMaskStrategy();
    private final IdCardMaskStrategy idCard = new IdCardMaskStrategy();
    private final CustomMaskStrategy custom = new CustomMaskStrategy();

    @Test
    void builtInRulesMaskBySpecifiedBoundaries() {
        assertThat(phone.mask(new DictionaryMaskConfig("PHONE", null, null), "13800138000"))
                .isEqualTo("138****8000");
        assertThat(phone.mask(new DictionaryMaskConfig("PHONE", null, null), "1234567"))
                .isEqualTo("*******");
        assertThat(phone.mask(new DictionaryMaskConfig("PHONE", null, null), "123"))
                .isEqualTo("***");

        assertThat(email.mask(new DictionaryMaskConfig("EMAIL", null, null), "alice@example.com"))
                .isEqualTo("a****@example.com");
        assertThat(email.mask(new DictionaryMaskConfig("EMAIL", null, null), "a@example.com"))
                .isEqualTo("*@example.com");
        assertThat(email.mask(new DictionaryMaskConfig("EMAIL", null, null), "not-an-email"))
                .isEqualTo("************");
        assertThat(email.mask(new DictionaryMaskConfig("EMAIL", null, null), "@example.com"))
                .isEqualTo("************");
        assertThat(email.mask(new DictionaryMaskConfig("EMAIL", null, null), "alice@"))
                .isEqualTo("******");

        assertThat(name.mask(new DictionaryMaskConfig("NAME", null, null), "张三")).isEqualTo("张*");
        assertThat(name.mask(new DictionaryMaskConfig("NAME", null, null), "欧阳娜娜"))
                .isEqualTo("欧***");
        assertThat(name.mask(new DictionaryMaskConfig("NAME", null, null), "李")).isEqualTo("*");

        assertThat(idCard.mask(new DictionaryMaskConfig("ID_CARD", null, null), "110101199001011234"))
                .isEqualTo("110101********1234");
        assertThat(idCard.mask(new DictionaryMaskConfig("ID_CARD", null, null), "1234567890"))
                .isEqualTo("**********");

        DictionaryMaskConfig customConfig = custom.normalize(new DictionaryMaskConfig("custom", 1, 2));
        assertThat(customConfig).isEqualTo(new DictionaryMaskConfig("CUSTOM", 1, 2));
        assertThat(custom.mask(customConfig, "abcdef")).isEqualTo("a***ef");
        assertThat(custom.mask(customConfig, "abc")).isEqualTo("***");
        assertThat(phone.mask(null, null)).isNull();
        assertThat(email.mask(null, null)).isNull();
        assertThat(name.mask(null, null)).isNull();
        assertThat(idCard.mask(null, null)).isNull();
        assertThat(custom.mask(customConfig, null)).isNull();
    }

    @Test
    void rejectsInvalidRuleConfiguration() {
        assertDisplayInvalid(() -> phone.normalize(new DictionaryMaskConfig("PHONE", 1, null)));
        assertDisplayInvalid(() -> email.normalize(new DictionaryMaskConfig("EMAIL", null, 1)));
        assertDisplayInvalid(() -> name.normalize(new DictionaryMaskConfig("NAME", 0, 0)));
        assertDisplayInvalid(() -> idCard.normalize(new DictionaryMaskConfig("ID_CARD", 1, 1)));
        assertDisplayInvalid(() -> custom.normalize(new DictionaryMaskConfig("CUSTOM", null, 1)));
        assertDisplayInvalid(() -> custom.normalize(new DictionaryMaskConfig("CUSTOM", 1, null)));
        assertDisplayInvalid(() -> custom.normalize(new DictionaryMaskConfig("CUSTOM", -1, 1)));
        assertDisplayInvalid(() -> custom.normalize(new DictionaryMaskConfig("CUSTOM", 0, 0)));
    }

    @Test
    void resolverNormalizesTypeExtendsCustomRulesAndFailsClosed() {
        DictionaryMaskResolver resolver = new DictionaryMaskResolver(List.of(
                phone, email, name, idCard, custom, new BankCardMaskStrategy()));
        assertThat(resolver.normalize(new DictionaryMaskConfig(" phone ", null, null)))
                .isEqualTo(new DictionaryMaskConfig("PHONE", null, null));
        assertThat(resolver.normalize(new DictionaryMaskConfig("bank_card", 4, 4)))
                .isEqualTo(new DictionaryMaskConfig("BANK_CARD", 4, 4));
        assertThat(resolver.mask(new DictionaryMaskConfig("bank_card", 4, 4), "6222021234567890"))
                .isEqualTo("6222********7890");

        assertDisplayInvalid(() -> resolver.normalize(null));
        assertDisplayInvalid(() -> resolver.normalize(new DictionaryMaskConfig(" ", null, null)));
        assertDisplayInvalid(() -> resolver.normalize(new DictionaryMaskConfig("UNKNOWN", null, null)));
        assertMaskFailed(() -> resolver.mask(null, "13800138000"));
        assertMaskFailed(() -> resolver.mask(new DictionaryMaskConfig("UNKNOWN", null, null), "13800138000"));
        assertMaskFailed(() -> resolver.mask(new DictionaryMaskConfig("PHONE", 1, null), "13800138000"));
    }

    @Test
    void orderedCustomRuleOverridesBuiltInRule() {
        DictionaryMaskResolver resolver = new DictionaryMaskResolver(List.of(phone, new OverridePhoneMaskStrategy()));
        assertThat(resolver.mask(new DictionaryMaskConfig("PHONE", null, null), "13800138000"))
                .isEqualTo("custom-mask");
    }

    private static void assertDisplayInvalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOf(DictionaryException.class)
                .satisfies(error -> assertThat(((DictionaryException) error).getCode())
                        .isEqualTo(DictionaryErrors.DISPLAY_CONFIG_INVALID.code()));
    }

    private static void assertMaskFailed(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOf(DictionaryException.class)
                .satisfies(error -> assertThat(((DictionaryException) error).getCode())
                        .isEqualTo(DictionaryErrors.MASK_FAILED.code()));
    }

    private static final class BankCardMaskStrategy implements DictionaryMaskStrategy {

        @Override
        public String type() {
            return "BANK_CARD";
        }

        @Override
        public DictionaryMaskConfig normalize(DictionaryMaskConfig config) {
            if (config.prefix() == null || config.suffix() == null
                    || config.prefix() < 0 || config.suffix() < 0
                    || config.prefix() + config.suffix() <= 0) {
                throw MaskSupport.invalidConfig();
            }
            return new DictionaryMaskConfig(type(), config.prefix(), config.suffix());
        }

        @Override
        public String mask(DictionaryMaskConfig config, String value) {
            int prefix = config.prefix();
            int suffix = config.suffix();
            return value.substring(0, prefix)
                    + MaskSupport.stars(value.length() - prefix - suffix)
                    + value.substring(value.length() - suffix);
        }
    }

    @Order(-10)
    private static final class OverridePhoneMaskStrategy implements DictionaryMaskStrategy {

        @Override
        public String type() {
            return "PHONE";
        }

        @Override
        public DictionaryMaskConfig normalize(DictionaryMaskConfig config) {
            return new DictionaryMaskConfig(type(), null, null);
        }

        @Override
        public String mask(DictionaryMaskConfig config, String value) {
            return "custom-mask";
        }
    }
}
