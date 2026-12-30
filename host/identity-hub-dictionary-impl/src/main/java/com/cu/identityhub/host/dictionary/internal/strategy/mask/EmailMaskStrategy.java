package com.cu.identityhub.host.dictionary.internal.strategy.mask;

import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import com.cu.identityhub.host.dictionary.DictionaryMaskStrategy;

/**
 * EMAIL 脱敏规则：保留本地部分首字符与 `@` 后域名，本地部分其余字符按个数补 `*`；
 * 本地部分长度为 1 时本地字符也掩码，缺少 `@` 或本地部分/域名为空时全掩码。
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class EmailMaskStrategy implements DictionaryMaskStrategy {

    /** 规则类型常量。 */
    public static final String TYPE = "EMAIL";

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
        int at = value.indexOf('@');
        if (at <= 0 || at == value.length() - 1) {
            return MaskSupport.stars(value.length());
        }
        String local = value.substring(0, at);
        String domain = value.substring(at + 1);
        if (local.length() == 1) {
            return "*@" + domain;
        }
        return local.substring(0, 1) + MaskSupport.stars(local.length() - 1) + "@" + domain;
    }
}
