package com.cu.identityhub.host.dictionary.internal;

import com.cu.identityhub.core.exception.ErrorDefinition;
import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;
import com.cu.identityhub.host.dictionary.DictionaryOption;
import com.cu.identityhub.host.dictionary.DictionaryValueTypes;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 数据字典共享规则：统一编码/名称校验、类型专属配置校验、四值类型值规范化与选项处理。
 *
 * <p>定义管理与值读写共用本类，确保默认值、定义配置与业务保存值使用同一规则；
 * 错误消息不包含敏感值或存储密文。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
final class DictionaryValueRules {

    /** 字典编码规则：与统一 code 规则一致，最长 64，不允许冒号。 */
    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Za-z0-9](?:[A-Za-z0-9._-]{0,62}[A-Za-z0-9])?$");

    /** 普通十进制写法：可选负号、整数与可选小数，不允许空白、正号、千分位与科学计数法。 */
    private static final Pattern DECIMAL_PATTERN = Pattern.compile("^-?\\d+(\\.\\d+)?$");

    /** 字典名称最大长度。 */
    private static final int MAX_NAME_LENGTH = 128;

    /** 字典备注最大长度。 */
    private static final int MAX_REMARK_LENGTH = 255;

    private DictionaryValueRules() {
    }

    /**
     * 校验并规范化后的字典定义约束。
     *
     * @param valueType 规范化值类型
     * @param maxLength TEXT 最大长度，其它类型为 null
     * @param maxValue  NUMBER 规范化最大值，其它类型为 null
     * @param options   LIST 选项，其它类型为空列表
     * @author kewen
     * @since 2026-12-30
     */
    record ValueSpec(String valueType, Integer maxLength, String maxValue, List<DictionaryOption> options) {
    }

    /**
     * 规范化值类型，空白默认 TEXT。
     *
     * @param valueType 原始值类型
     * @return 规范化值类型
     */
    static String normalizeValueType(String valueType) {
        if (isBlank(valueType)) {
            return DictionaryValueTypes.TEXT;
        }
        String normalized = valueType.trim();
        if (!DictionaryValueTypes.TEXT.equals(normalized)
                && !DictionaryValueTypes.NUMBER.equals(normalized)
                && !DictionaryValueTypes.LIST.equals(normalized)
                && !DictionaryValueTypes.BOOLEAN.equals(normalized)) {
            throw fieldError("valueType", "UNSUPPORTED");
        }
        return normalized;
    }

    /**
     * 校验并规范化类型专属配置。
     *
     * @param valueType 值类型
     * @param maxLength TEXT 最大明文长度
     * @param maxValue  NUMBER 最大十进制值
     * @param options   LIST 选项
     * @return 规范化约束
     */
    static ValueSpec normalizeSpec(String valueType, Integer maxLength, String maxValue,
                                   List<DictionaryOption> options) {
        String type = normalizeValueType(valueType);
        switch (type) {
            case DictionaryValueTypes.TEXT:
                if (maxLength == null || maxLength <= 0) {
                    throw fieldError("maxLength", "POSITIVE_INTEGER_REQUIRED");
                }
                return new ValueSpec(type, maxLength, null, List.of());
            case DictionaryValueTypes.NUMBER:
                String normalizedMax = normalizeDecimal(maxValue, DictionaryErrors.INVALID_FIELD,
                        "maxValue", "DECIMAL_REQUIRED");
                return new ValueSpec(type, null, normalizedMax, List.of());
            case DictionaryValueTypes.LIST:
                return new ValueSpec(type, null, null, normalizeOptions(options));
            case DictionaryValueTypes.BOOLEAN:
                return new ValueSpec(type, null, null, List.of());
            default:
                throw fieldError("valueType", "UNSUPPORTED");
        }
    }

    /**
     * 校验并规范化待保存字典值，空白返回 null 表示清除。
     *
     * @param spec     定义约束
     * @param rawValue 原始值
     * @return 规范化值；空白时为 null
     */
    static String normalizeValue(ValueSpec spec, String rawValue) {
        return normalizeValue(spec, rawValue, DictionaryErrors.VALUE_INVALID, "dicts");
    }

    /**
     * 校验并规范化默认值，错误归入定义字段校验。
     *
     * @param spec     定义约束
     * @param rawValue 原始默认值
     * @return 规范化默认值；空白时为 null
     */
    static String normalizeDefaultValue(ValueSpec spec, String rawValue) {
        return normalizeValue(spec, rawValue, DictionaryErrors.INVALID_FIELD, "defaultValue");
    }

    private static String normalizeValue(ValueSpec spec, String rawValue, ErrorDefinition error, String field) {
        if (spec == null) {
            throw fieldError("valueType", "SPEC_REQUIRED");
        }
        if (isBlank(rawValue)) {
            return null;
        }
        switch (spec.valueType()) {
            case DictionaryValueTypes.TEXT:
                if (rawValue.length() > spec.maxLength()) {
                    throw valueError(error, field, "TOO_LONG");
                }
                return rawValue;
            case DictionaryValueTypes.NUMBER:
                String normalized = normalizeDecimal(rawValue, error, field, "DECIMAL_REQUIRED");
                if (new BigDecimal(normalized).compareTo(new BigDecimal(spec.maxValue())) > 0) {
                    throw valueError(error, field, "ABOVE_MAX");
                }
                return normalized;
            case DictionaryValueTypes.LIST:
                for (DictionaryOption option : spec.options()) {
                    if (option.value().equals(rawValue)) {
                        return rawValue;
                    }
                }
                throw valueError(error, field, "OPTION_NOT_ALLOWED");
            case DictionaryValueTypes.BOOLEAN:
                if (!"true".equals(rawValue) && !"false".equals(rawValue)) {
                    throw valueError(error, field, "BOOLEAN_REQUIRED");
                }
                return rawValue;
            default:
                throw fieldError("valueType", "UNSUPPORTED");
        }
    }

    /**
     * 校验并规范化列表选项：去空白、非空、value 唯一并保持顺序。
     *
     * @param options 原始选项
     * @return 有序不可变选项列表
     */
    static List<DictionaryOption> normalizeOptions(List<DictionaryOption> options) {
        if (options == null || options.isEmpty()) {
            throw fieldError("options", "REQUIRED");
        }
        List<DictionaryOption> result = new ArrayList<>(options.size());
        Set<String> seen = new HashSet<>();
        for (DictionaryOption option : options) {
            if (option == null) {
                throw fieldError("options", "NULL_ITEM");
            }
            if (isBlank(option.value())) {
                throw fieldError("options", "VALUE_REQUIRED");
            }
            if (isBlank(option.label())) {
                throw fieldError("options", "LABEL_REQUIRED");
            }
            String value = option.value().trim();
            if (!seen.add(value)) {
                throw fieldError("options", "DUPLICATE_VALUE");
            }
            result.add(new DictionaryOption(value, option.label().trim()));
        }
        return List.copyOf(result);
    }

    /**
     * 校验并规范化普通十进制文本：使用 BigDecimal 去尾零，零统一为 0。
     *
     * @param raw   原始文本
     * @param error 错误定义
     * @param field 出错字段
     * @param code  错误详情码
     * @return 规范化十进制字符串
     */
    static String normalizeDecimal(String raw, ErrorDefinition error, String field, String code) {
        if (raw == null || !DECIMAL_PATTERN.matcher(raw).matches()) {
            throw valueError(error, field, code);
        }
        BigDecimal decimal;
        try {
            decimal = new BigDecimal(raw);
        } catch (NumberFormatException e) {
            throw valueError(error, field, code);
        }
        if (decimal.compareTo(BigDecimal.ZERO) == 0) {
            return "0";
        }
        return decimal.stripTrailingZeros().toPlainString();
    }

    /**
     * 校验目标类型非空并去首尾空白。
     *
     * @param raw 原始类型
     * @return 去空白类型
     */
    static String requireType(String raw) {
        if (isBlank(raw)) {
            throw fieldError("type", "REQUIRED");
        }
        return raw.trim();
    }

    /**
     * 校验字典编码格式并去首尾空白。
     *
     * @param raw 原始编码
     * @return 规范化编码
     */
    static String requireCode(String raw) {
        if (isBlank(raw)) {
            throw fieldError("code", "REQUIRED");
        }
        String code = raw.trim();
        if (code.length() > 64 || !CODE_PATTERN.matcher(code).matches()) {
            throw fieldError("code", "INVALID_CODE");
        }
        return code;
    }

    /**
     * 校验名称非空、去空白并限制长度。
     *
     * @param raw 原始名称
     * @return 规范化名称
     */
    static String requireName(String raw) {
        if (isBlank(raw)) {
            throw fieldError("name", "REQUIRED");
        }
        String name = raw.trim();
        if (name.length() > MAX_NAME_LENGTH) {
            throw fieldError("name", "TOO_LONG");
        }
        return name;
    }

    /**
     * 规范化可选备注：去空白，空白归一为 null，超长拒绝。
     *
     * @param raw 原始备注
     * @return 规范化备注或 null
     */
    static String normalizeRemark(String raw) {
        if (isBlank(raw)) {
            return null;
        }
        String remark = raw.trim();
        if (remark.length() > MAX_REMARK_LENGTH) {
            throw fieldError("remark", "TOO_LONG");
        }
        return remark;
    }

    /**
     * 判断字符串是否为 null 或空白。
     *
     * @param value 字符串
     * @return 空白返回 true
     */
    static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static DictionaryException fieldError(String field, String code) {
        return new DictionaryException(DictionaryErrors.INVALID_FIELD, field, field + ": " + code);
    }

    private static DictionaryException valueError(ErrorDefinition error, String field, String code) {
        return new DictionaryException(error, field, field + ": " + code);
    }
}
