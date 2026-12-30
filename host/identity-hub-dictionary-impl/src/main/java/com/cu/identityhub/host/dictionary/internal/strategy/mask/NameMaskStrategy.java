package com.cu.identityhub.host.dictionary.internal.strategy.mask;

import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import com.cu.identityhub.host.dictionary.DictionaryMaskStrategy;

/**
 * NAME 脱敏规则：保留首字符，其余按原字符数补 `*`；单字符时全掩码。
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class NameMaskStrategy implements DictionaryMaskStrategy {

    /** 规则类型常量。 */
    public static final String TYPE = "NAME";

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
        if (value.length() == 1) {
            return "*";
        }
        return value.substring(0, 1) + MaskSupport.stars(value.length() - 1);
    }
}
