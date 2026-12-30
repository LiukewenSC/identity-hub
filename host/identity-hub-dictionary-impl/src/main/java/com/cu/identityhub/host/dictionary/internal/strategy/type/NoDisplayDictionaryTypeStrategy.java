package com.cu.identityhub.host.dictionary.internal.strategy.type;

import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import com.cu.identityhub.host.dictionary.internal.strategy.DictionaryMaskResolver;

/**
 * 不支持展示加密的字典类型策略基类：未开启时归一化为 null，尝试开启直接拒绝。
 *
 * @author kewen
 * @since 2026-12-31
 */
public abstract class NoDisplayDictionaryTypeStrategy extends AbstractDictionaryTypeStrategy {

    /**
     * 创建不支持展示加密的类型策略。
     *
     * @param maskResolver 脱敏规则解析组件
     */
    protected NoDisplayDictionaryTypeStrategy(DictionaryMaskResolver maskResolver) {
        super(maskResolver);
    }

    @Override
    public boolean supportsDisplayEncryption(String valueType) {
        return false;
    }

    /**
     * 该类型下任何值类型都不支持展示加密。
     *
     * @param valueType        值类型
     * @param displayEncrypted 是否开启展示加密
     * @param maskConfig       原始规则配置
     * @return 未开启时返回 null
     */
    @Override
    public DictionaryMaskConfig normalizeDisplayConfig(String valueType, boolean displayEncrypted,
                                                       DictionaryMaskConfig maskConfig) {
        if (!displayEncrypted) {
            return null;
        }
        throw displayInvalid("displayEncrypted", "UNSUPPORTED");
    }
}
