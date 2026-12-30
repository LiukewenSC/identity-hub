package com.cu.identityhub.host.dictionary.internal.strategy.mask;

import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import com.cu.identityhub.host.dictionary.DictionaryMaskStrategy;

/**
 * ID_CARD 脱敏规则：保留前 6 与后 4 字符，中间按原字符数补 `*`；总长不超过 10 时全掩码。
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class IdCardMaskStrategy implements DictionaryMaskStrategy {

    /** 规则类型常量。 */
    public static final String TYPE = "ID_CARD";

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
        if (value.length() <= 10) {
            return MaskSupport.stars(value.length());
        }
        return value.substring(0, 6) + MaskSupport.stars(value.length() - 10)
                + value.substring(value.length() - 4);
    }
}
