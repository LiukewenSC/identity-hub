package com.cu.identityhub.host.dictionary.internal.strategy.type;

import com.cu.identityhub.host.dictionary.DictionaryTypes;
import com.cu.identityhub.host.dictionary.internal.strategy.DictionaryMaskResolver;

/**
 * DEPT 字典类型策略：不支持展示加密，读取按原值返回。
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class DepartmentDictionaryTypeStrategy extends NoDisplayDictionaryTypeStrategy {

    /**
     * 创建 DEPT 类型策略。
     *
     * @param maskResolver 脱敏规则解析组件
     */
    public DepartmentDictionaryTypeStrategy(DictionaryMaskResolver maskResolver) {
        super(maskResolver);
    }

    @Override
    public String type() {
        return DictionaryTypes.DEPT;
    }
}
