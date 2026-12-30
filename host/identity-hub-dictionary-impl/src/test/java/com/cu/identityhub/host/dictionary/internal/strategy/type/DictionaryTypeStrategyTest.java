package com.cu.identityhub.host.dictionary.internal.strategy.type;

import com.cu.identityhub.host.dictionary.DictionaryDefinitionView;
import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;
import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import com.cu.identityhub.host.dictionary.internal.strategy.DictionaryMaskResolver;
import com.cu.identityhub.host.dictionary.internal.strategy.DictionaryTypeResolver;
import com.cu.identityhub.host.dictionary.internal.strategy.mask.CustomMaskStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.mask.EmailMaskStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.mask.IdCardMaskStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.mask.NameMaskStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.mask.PhoneMaskStrategy;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证字典类型策略的展示加密允许范围、规则配置校验、读取脱敏、回写保护与失效关闭。
 *
 * @author kewen
 * @since 2026-12-31
 */
class DictionaryTypeStrategyTest {

    private final DictionaryMaskResolver maskResolver = new DictionaryMaskResolver(List.of(
            new PhoneMaskStrategy(), new EmailMaskStrategy(), new NameMaskStrategy(),
            new IdCardMaskStrategy(), new CustomMaskStrategy()));

    private final DictionaryTypeResolver resolver = new DictionaryTypeResolver(List.of(
            new UserDictionaryTypeStrategy(maskResolver),
            new DepartmentDictionaryTypeStrategy(maskResolver),
            new RoleDictionaryTypeStrategy(maskResolver)), maskResolver);

    @Test
    void onlyUserTextAndNumberMayEnableDisplayEncryption() {
        assertThat(resolver.resolve("USER").supportsDisplayEncryption("TEXT")).isTrue();
        assertThat(resolver.resolve("USER").supportsDisplayEncryption("NUMBER")).isTrue();
        assertThat(resolver.resolve("USER").supportsDisplayEncryption("LIST")).isFalse();
        assertThat(resolver.resolve("USER").supportsDisplayEncryption("BOOLEAN")).isFalse();
        assertThat(resolver.resolve("DEPT").supportsDisplayEncryption("TEXT")).isFalse();
        assertThat(resolver.resolve("ROLE").supportsDisplayEncryption("NUMBER")).isFalse();
        assertThat(resolver.resolve("UNKNOWN").supportsDisplayEncryption("TEXT")).isFalse();

        DictionaryMaskConfig phone = new DictionaryMaskConfig("PHONE", null, null);
        assertThat(resolver.normalizeDisplayConfig("USER", "TEXT", true, phone))
                .isEqualTo(new DictionaryMaskConfig("PHONE", null, null));
        assertThat(resolver.normalizeDisplayConfig("USER", "NUMBER", true,
                new DictionaryMaskConfig("custom", 1, 2)))
                .isEqualTo(new DictionaryMaskConfig("CUSTOM", 1, 2));
        assertThat(resolver.normalizeDisplayConfig("USER", "TEXT", false, phone)).isNull();
        assertThat(resolver.normalizeDisplayConfig("DEPT", "TEXT", false, phone)).isNull();
        assertThat(resolver.normalizeDisplayConfig("ROLE", "LIST", false, null)).isNull();
        assertThat(resolver.normalizeDisplayConfig("UNKNOWN", "TEXT", false, phone)).isNull();

        assertDisplayInvalid(() -> resolver.normalizeDisplayConfig("DEPT", "TEXT", true, phone),
                "displayEncrypted");
        assertDisplayInvalid(() -> resolver.normalizeDisplayConfig("ROLE", "NUMBER", true, phone),
                "displayEncrypted");
        assertDisplayInvalid(() -> resolver.normalizeDisplayConfig("UNKNOWN", "TEXT", true, phone),
                "displayEncrypted");
        assertDisplayInvalid(() -> resolver.normalizeDisplayConfig("USER", "LIST", true, phone),
                "displayEncrypted");
        assertDisplayInvalid(() -> resolver.normalizeDisplayConfig("USER", "BOOLEAN", true, phone),
                "displayEncrypted");
        assertDisplayInvalid(() -> resolver.normalizeDisplayConfig("USER", "TEXT", true, null),
                "maskConfig");
        assertDisplayInvalid(() -> resolver.normalizeDisplayConfig("USER", "TEXT", true,
                new DictionaryMaskConfig("UNKNOWN", null, null)), "maskConfig");
    }

    @Test
    void resolvesDisplayMaskingAndEchoProtectionByDefinition() {
        DictionaryDefinitionView phone = definition("USER", true,
                new DictionaryMaskConfig("PHONE", null, null));
        assertThat(resolver.maskForDisplay(phone, "13800138000")).isEqualTo("138****8000");
        assertThat(resolver.protectMaskedEcho(phone)).isTrue();

        DictionaryDefinitionView storageOnly = definition("USER", false, null);
        assertThat(resolver.maskForDisplay(storageOnly, "13800138000")).isEqualTo("13800138000");
        assertThat(resolver.protectMaskedEcho(storageOnly)).isFalse();

        DictionaryDefinitionView dept = definition("DEPT", false, null);
        assertThat(resolver.maskForDisplay(dept, "plain")).isEqualTo("plain");
        assertThat(resolver.protectMaskedEcho(dept)).isFalse();

        DictionaryDefinitionView missingConfig = definition("USER", true, null);
        assertMaskFailed(() -> resolver.maskForDisplay(missingConfig, "secret"));
        DictionaryDefinitionView unknownRule = definition("USER", true,
                new DictionaryMaskConfig("UNKNOWN", null, null));
        assertMaskFailed(() -> resolver.maskForDisplay(unknownRule, "secret"));
        DictionaryDefinitionView unknownType = definition("UNKNOWN", true,
                new DictionaryMaskConfig("PHONE", null, null));
        assertMaskFailed(() -> resolver.maskForDisplay(unknownType, "13800138000"));
        assertThat(resolver.maskForDisplay(definition("UNKNOWN", false, null), "plain")).isEqualTo("plain");
    }

    @Test
    void customTypeStrategyExtendsDisplayRules() {
        DictionaryTypeResolver customResolver = new DictionaryTypeResolver(List.of(new TeamTypeStrategy(maskResolver)),
                maskResolver);
        assertThat(customResolver.normalizeDisplayConfig("TEAM", "TEXT", true,
                new DictionaryMaskConfig("EMAIL", null, null)))
                .isEqualTo(new DictionaryMaskConfig("EMAIL", null, null));
        assertDisplayInvalid(() -> customResolver.normalizeDisplayConfig("TEAM", "NUMBER", true,
                new DictionaryMaskConfig("EMAIL", null, null)), "displayEncrypted");
        DictionaryDefinitionView team = definition("TEAM", true,
                new DictionaryMaskConfig("EMAIL", null, null));
        assertThat(customResolver.maskForDisplay(team, "alice@example.com"))
                .isEqualTo("a****@example.com");
        assertThat(customResolver.protectMaskedEcho(team)).isTrue();
    }

    private static DictionaryDefinitionView definition(String type, boolean displayEncrypted,
                                                       DictionaryMaskConfig maskConfig) {
        return new DictionaryDefinitionView(1L, type, "code", "名称", "TEXT", 64, null, null,
                false, displayEncrypted, maskConfig, null, null, 1L, 1L);
    }

    private static void assertDisplayInvalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable call,
                                             String field) {
        assertThatThrownBy(call)
                .isInstanceOf(DictionaryException.class)
                .satisfies(error -> {
                    DictionaryException exception = (DictionaryException) error;
                    assertThat(exception.getCode()).isEqualTo(DictionaryErrors.DISPLAY_CONFIG_INVALID.code());
                    assertThat(exception.getField()).isEqualTo(field);
                });
    }

    private static void assertMaskFailed(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOf(DictionaryException.class)
                .satisfies(error -> assertThat(((DictionaryException) error).getCode())
                        .isEqualTo(DictionaryErrors.MASK_FAILED.code()));
    }

    private static final class TeamTypeStrategy extends AbstractDictionaryTypeStrategy {

        private TeamTypeStrategy(DictionaryMaskResolver maskResolver) {
            super(maskResolver);
        }

        @Override
        public String type() {
            return "TEAM";
        }

        @Override
        public boolean supportsDisplayEncryption(String valueType) {
            return "TEXT".equals(valueType);
        }

        @Override
        public DictionaryMaskConfig normalizeDisplayConfig(String valueType, boolean displayEncrypted,
                                                           DictionaryMaskConfig maskConfig) {
            if (!displayEncrypted) {
                return null;
            }
            if (!supportsDisplayEncryption(valueType)) {
                throw displayInvalid("displayEncrypted", "UNSUPPORTED");
            }
            if (maskConfig == null) {
                throw displayInvalid("maskConfig", "REQUIRED");
            }
            return maskResolver().normalize(maskConfig);
        }
    }
}
