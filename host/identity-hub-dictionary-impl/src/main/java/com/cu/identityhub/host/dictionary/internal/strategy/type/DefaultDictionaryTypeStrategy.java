package com.cu.identityhub.host.dictionary.internal.strategy.type;

import com.cu.identityhub.host.dictionary.DictionaryDefinitionView;
import com.cu.identityhub.host.dictionary.internal.strategy.DictionaryMaskResolver;

/**
 * 兜底字典类型策略：未注册专属展示策略的类型使用本策略，不允许开启展示加密；
 * 读取到异常开启展示加密的数据时按脱敏失败关闭，不回退明文。
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class DefaultDictionaryTypeStrategy extends NoDisplayDictionaryTypeStrategy {

    /**
     * 创建兜底类型策略。
     *
     * @param maskResolver 脱敏规则解析组件
     */
    public DefaultDictionaryTypeStrategy(DictionaryMaskResolver maskResolver) {
        super(maskResolver);
    }

    @Override
    public String type() {
        return "";
    }

    /**
     * 未注册专属类型策略却存在展示加密定义属于非法数据，读取时直接失败关闭。
     *
     * @param definition 字典定义
     * @param plainValue 生效明文
     * @return 未开启展示加密时原样返回
     */
    @Override
    public String maskForDisplay(DictionaryDefinitionView definition, String plainValue) {
        if (definition != null && Boolean.TRUE.equals(definition.displayEncrypted())) {
            throw maskFailed();
        }
        return plainValue;
    }
}
