package com.cu.identityhub.host.dictionary.internal;

import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;
import com.cu.identityhub.host.dictionary.DictionaryOption;
import com.cu.identityhub.host.dictionary.DictionaryValueTypes;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证数据字典共享规则的类型配置、十进制规范化与四值类型校验边界。
 *
 * @author kewen
 * @since 2026-12-30
 */
class DictionaryValueRulesTest {

    @Test
    void normalizesTypeSpecifications() {
        DictionaryValueRules.ValueSpec text = DictionaryValueRules.normalizeSpec("", 5, null, null);
        assertThat(text.valueType()).isEqualTo(DictionaryValueTypes.TEXT);
        assertThat(text.maxLength()).isEqualTo(5);
        assertThat(text.maxValue()).isNull();
        assertThat(text.options()).isEmpty();

        DictionaryValueRules.ValueSpec number = DictionaryValueRules.normalizeSpec("NUMBER", null, "0010.50", null);
        assertThat(number.maxLength()).isNull();
        assertThat(number.maxValue()).isEqualTo("10.5");

        List<DictionaryOption> options = List.of(
                new DictionaryOption(" HIGH ", " 高级 "), new DictionaryOption("LOW", "低级"));
        DictionaryValueRules.ValueSpec list = DictionaryValueRules.normalizeSpec("LIST", 8, "2", options);
        assertThat(list.maxLength()).isNull();
        assertThat(list.maxValue()).isNull();
        assertThat(list.options()).containsExactly(
                new DictionaryOption("HIGH", "高级"), new DictionaryOption("LOW", "低级"));

        DictionaryValueRules.ValueSpec bool = DictionaryValueRules.normalizeSpec("BOOLEAN", 8, "2", options);
        assertThat(bool.maxLength()).isNull();
        assertThat(bool.maxValue()).isNull();
        assertThat(bool.options()).isEmpty();
    }

    @Test
    void rejectsInvalidDefinitionConfigurations() {
        assertThatThrownBy(() -> DictionaryValueRules.normalizeSpec("UNKNOWN", null, null, null))
                .isInstanceOf(DictionaryException.class);
        assertThatThrownBy(() -> DictionaryValueRules.normalizeSpec("TEXT", null, null, null))
                .hasMessageContaining("maxLength");
        assertThatThrownBy(() -> DictionaryValueRules.normalizeSpec("TEXT", 0, null, null))
                .hasMessageContaining("maxLength");
        assertThatThrownBy(() -> DictionaryValueRules.normalizeSpec("NUMBER", null, "1e3", null))
                .hasMessageContaining("maxValue");
        assertThatThrownBy(() -> DictionaryValueRules.normalizeSpec("LIST", null, null, List.of()))
                .hasMessageContaining("options");
        assertThatThrownBy(() -> DictionaryValueRules.normalizeSpec("LIST", null, null,
                List.of(new DictionaryOption("A", "A"), new DictionaryOption("A", "B"))))
                .hasMessageContaining("options");
        assertThatThrownBy(() -> DictionaryValueRules.normalizeSpec("LIST", null, null,
                List.of(new DictionaryOption("A", " "))))
                .hasMessageContaining("options");
    }

    @Test
    void validatesAndNormalizesNumberValues() {
        DictionaryValueRules.ValueSpec spec = DictionaryValueRules.normalizeSpec("NUMBER", null, "100.5", null);
        assertThat(DictionaryValueRules.normalizeValue(spec, "100.5")).isEqualTo("100.5");
        assertThat(DictionaryValueRules.normalizeValue(spec, "-20")).isEqualTo("-20");
        assertThat(DictionaryValueRules.normalizeValue(spec, "0010.50")).isEqualTo("10.5");
        assertThat(DictionaryValueRules.normalizeValue(spec, "0.00")).isEqualTo("0");
        assertThat(DictionaryValueRules.normalizeValue(spec, "-0.00")).isEqualTo("0");
        assertThat(DictionaryValueRules.normalizeValue(spec, "  ")).isNull();

        for (String invalid : List.of("100.51", "101", "1e3", "1,000", "+10", " 10 ", "NaN", ".5", "5.")) {
            assertThatThrownBy(() -> DictionaryValueRules.normalizeValue(spec, invalid))
                    .as(invalid)
                    .isInstanceOf(DictionaryException.class)
                    .satisfies(error -> assertThat(((DictionaryException) error).getCode())
                            .isEqualTo(DictionaryErrors.VALUE_INVALID.code()));
        }
    }

    @Test
    void validatesTextBooleanAndListValues() {
        DictionaryValueRules.ValueSpec text = DictionaryValueRules.normalizeSpec("TEXT", 4, null, null);
        assertThat(DictionaryValueRules.normalizeValue(text, "abcd")).isEqualTo("abcd");
        assertThatThrownBy(() -> DictionaryValueRules.normalizeValue(text, "abcde"))
                .isInstanceOf(DictionaryException.class);

        DictionaryValueRules.ValueSpec bool = DictionaryValueRules.normalizeSpec("BOOLEAN", null, null, null);
        assertThat(DictionaryValueRules.normalizeValue(bool, "true")).isEqualTo("true");
        assertThat(DictionaryValueRules.normalizeValue(bool, "false")).isEqualTo("false");
        for (String invalid : List.of("TRUE", "1", "yes", " true ")) {
            assertThatThrownBy(() -> DictionaryValueRules.normalizeValue(bool, invalid))
                    .isInstanceOf(DictionaryException.class);
        }

        DictionaryValueRules.ValueSpec list = DictionaryValueRules.normalizeSpec("LIST", null, null,
                List.of(new DictionaryOption("HIGH", "高级"), new DictionaryOption("LOW", "低级")));
        assertThat(DictionaryValueRules.normalizeValue(list, "HIGH")).isEqualTo("HIGH");
        assertThatThrownBy(() -> DictionaryValueRules.normalizeValue(list, "高级"))
                .isInstanceOf(DictionaryException.class);
    }

    @Test
    void validatesCodesNamesAndRemarks() {
        assertThat(DictionaryValueRules.requireCode(" employee_no ")).isEqualTo("employee_no");
        assertThat(DictionaryValueRules.requireCode("job-level")).isEqualTo("job-level");
        assertThat(DictionaryValueRules.requireCode("level.v2")).isEqualTo("level.v2");
        for (String invalid : List.of("bad:code", "has space", "-leading", "trailing-", "a".repeat(65), "  ")) {
            assertThatThrownBy(() -> DictionaryValueRules.requireCode(invalid)).isInstanceOf(DictionaryException.class);
        }
        assertThat(DictionaryValueRules.requireName("  名称  ")).isEqualTo("名称");
        assertThatThrownBy(() -> DictionaryValueRules.requireName("a".repeat(129)))
                .isInstanceOf(DictionaryException.class);
        assertThat(DictionaryValueRules.normalizeRemark("   ")).isNull();
        assertThat(DictionaryValueRules.normalizeRemark(" note ")).isEqualTo("note");
        assertThatThrownBy(() -> DictionaryValueRules.normalizeRemark("a".repeat(256)))
                .isInstanceOf(DictionaryException.class);
    }
}
