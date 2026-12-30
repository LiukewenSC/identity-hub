package com.cu.identityhub.host.dictionary.internal;

import com.cu.identityhub.host.dictionary.internal.strategy.DictionaryMaskResolver;
import com.cu.identityhub.host.dictionary.internal.strategy.DictionaryTypeResolver;
import com.cu.identityhub.host.dictionary.internal.strategy.mask.CustomMaskStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.mask.EmailMaskStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.mask.IdCardMaskStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.mask.NameMaskStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.mask.PhoneMaskStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.type.DepartmentDictionaryTypeStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.type.RoleDictionaryTypeStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.type.UserDictionaryTypeStrategy;

import java.util.List;

/**
 * 数据字典测试共享的策略组装工厂：提供内置脱敏规则与内置类型策略的解析组件。
 *
 * @author kewen
 * @since 2026-12-31
 */
final class TestDictionaryStrategies {

    private TestDictionaryStrategies() {
    }

    static DictionaryMaskResolver maskResolver() {
        return new DictionaryMaskResolver(List.of(
                new PhoneMaskStrategy(), new EmailMaskStrategy(), new NameMaskStrategy(),
                new IdCardMaskStrategy(), new CustomMaskStrategy()));
    }

    static DictionaryTypeResolver typeResolver() {
        DictionaryMaskResolver maskResolver = maskResolver();
        return new DictionaryTypeResolver(List.of(
                new UserDictionaryTypeStrategy(maskResolver),
                new DepartmentDictionaryTypeStrategy(maskResolver),
                new RoleDictionaryTypeStrategy(maskResolver)), maskResolver);
    }
}
