package com.cu.identityhub.host.dictionary.internal.strategy.mask;

import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;

/**
 * 脱敏规则实现共享辅助：生成等长掩码字符与统一的配置非法错误。
 *
 * @author kewen
 * @since 2026-12-31
 */
final class MaskSupport {

    private MaskSupport() {
    }

    static String stars(int count) {
        if (count <= 0) {
            return "";
        }
        StringBuilder builder = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            builder.append('*');
        }
        return builder.toString();
    }

    static DictionaryException invalidConfig() {
        return new DictionaryException(DictionaryErrors.DISPLAY_CONFIG_INVALID, "maskConfig",
                "maskConfig: INVALID");
    }
}
