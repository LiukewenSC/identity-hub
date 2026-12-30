package com.cu.identityhub.host.dictionary.internal.strategy.mask;

import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import com.cu.identityhub.host.dictionary.DictionaryMaskStrategy;

/**
 * CUSTOM 脱敏规则：prefix/suffix 为非负整数且两者之和大于 0；长度大于两者之和时保留首 prefix 与尾 suffix，
 * 中间按原字符数补 `*`，否则全掩码。
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class CustomMaskStrategy implements DictionaryMaskStrategy {

    /** 规则类型常量。 */
    public static final String TYPE = "CUSTOM";

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public DictionaryMaskConfig normalize(DictionaryMaskConfig config) {
        if (config == null) {
            throw MaskSupport.invalidConfig();
        }
        Integer prefix = config.prefix();
        Integer suffix = config.suffix();
        if (prefix == null || suffix == null || prefix < 0 || suffix < 0
                || ((long) prefix + suffix) <= 0) {
            throw MaskSupport.invalidConfig();
        }
        return new DictionaryMaskConfig(TYPE, prefix, suffix);
    }

    @Override
    public String mask(DictionaryMaskConfig config, String value) {
        if (value == null) {
            return null;
        }
        if (config == null || config.prefix() == null || config.suffix() == null) {
            throw MaskSupport.invalidConfig();
        }
        int prefix = config.prefix();
        int suffix = config.suffix();
        if (value.length() <= prefix + suffix) {
            return MaskSupport.stars(value.length());
        }
        int end = value.length() - suffix;
        return value.substring(0, prefix) + MaskSupport.stars(end - prefix) + value.substring(end);
    }
}
