package com.cu.identityhub.host.dictionary.internal.strategy.type;

import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import com.cu.identityhub.host.dictionary.DictionaryTypes;
import com.cu.identityhub.host.dictionary.DictionaryValueTypes;
import com.cu.identityhub.host.dictionary.internal.strategy.DictionaryMaskResolver;

/**
 * USER 字典类型策略：展示加密仅允许 TEXT/NUMBER 值类型，开启时必须提供合法脱敏规则配置。
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class UserDictionaryTypeStrategy extends AbstractDictionaryTypeStrategy {

    /**
     * 创建 USER 类型策略。
     *
     * @param maskResolver 脱敏规则解析组件
     */
    public UserDictionaryTypeStrategy(DictionaryMaskResolver maskResolver) {
        super(maskResolver);
    }

    @Override
    public String type() {
        return DictionaryTypes.USER;
    }

    @Override
    public boolean supportsDisplayEncryption(String valueType) {
        return DictionaryValueTypes.TEXT.equals(valueType) || DictionaryValueTypes.NUMBER.equals(valueType);
    }

    /**
     * USER 展示加密配置校验：未开启返回 null；仅 TEXT/NUMBER 允许；开启时规则配置必填并交解析组件校验规范化。
     *
     * @param valueType        值类型
     * @param displayEncrypted 是否开启展示加密
     * @param maskConfig       原始规则配置
     * @return 规范化后的规则配置或 null
     */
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
        if (maskResolver() == null) {
            throw maskFailed();
        }
        return maskResolver().normalize(maskConfig);
    }
}
