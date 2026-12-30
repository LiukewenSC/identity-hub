package com.cu.identityhub.host.dictionary.internal.strategy.mask;

import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import com.cu.identityhub.host.dictionary.DictionaryMaskStrategy;

/**
 * PHONE 脱敏规则：保留前 3 与后 4 字符，中间按原字符数补 `*`；总长不超过 7 时全掩码。
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class PhoneMaskStrategy implements DictionaryMaskStrategy {

    /** 规则类型常量。 */
    public static final String TYPE = "PHONE";

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public DictionaryMaskConfig normalize(DictionaryMaskConfig config) {
        if (config == null || config.prefix() != null || config.suffix() != null) {
            throw MaskSupport.invalidConfig();
        }
        return new DictionaryMaskConfig(TYPE, null, null);
    }

    @Override
    public String mask(DictionaryMaskConfig config, String value) {
        if (value == null) {
            return null;
        }
        if (value.length() <= 7) {
            return MaskSupport.stars(value.length());
        }
        return value.substring(0, 3) + MaskSupport.stars(value.length() - 7)
                + value.substring(value.length() - 4);
    }
}
