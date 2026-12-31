package com.cu.identityhub.test.support;

import com.cu.identityhub.host.dictionary.DictionaryTypes;
import com.cu.identityhub.host.dictionary.DictionaryValueService;

import java.util.Collection;
import java.util.Map;

/**
 * 测试用无操作数据字典值服务：不保存值、默认返回空映射，供不关注字典语义的既有用例装配构造器。
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class NoopDictionaryValueService implements DictionaryValueService {

    /** 共享无状态实例。 */
    public static final NoopDictionaryValueService INSTANCE = new NoopDictionaryValueService();

    private NoopDictionaryValueService() {
    }

    @Override
    public boolean supportsType(String type) {
        return DictionaryTypes.USER.equals(type)
                || DictionaryTypes.DEPT.equals(type)
                || DictionaryTypes.ROLE.equals(type);
    }

    @Override
    public void replaceValues(String type, long targetId, Map<String, String> dicts) {
        // 测试替身：不保存值。
    }

    @Override
    public void replaceValuesOnUpdate(String type, long targetId, Map<String, String> dicts) {
        // 测试替身：不保存值。
    }

    @Override
    public Map<Long, Map<String, String>> mapValuesByTargets(String type, Collection<Long> targetIds) {
        return Map.of();
    }

    @Override
    public void deleteByTarget(String type, long targetId) {
        // 测试替身：无需清理。
    }

    @Override
    public void deleteByDefinition(long definitionId) {
        // 测试替身：无需清理。
    }
}
