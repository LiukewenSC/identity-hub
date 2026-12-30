package com.cu.identityhub.host.dictionary.internal;

import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;
import com.cu.identityhub.host.dictionary.DictionaryTypes;
import com.cu.identityhub.host.dictionary.DictionaryValueStrategy;
import com.cu.identityhub.host.dictionary.internal.repository.DictionaryRepository;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;

/**
 * 默认字典值存储策略：读写 dict_value 表，内置支持 USER、DEPT、ROLE，仅存取原始字符串。
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class DefaultDictionaryValueStrategy implements DictionaryValueStrategy {

    /** 数据字典仓储。 */
    private final DictionaryRepository repository;

    /**
     * 创建默认策略。
     *
     * @param repository 数据字典仓储
     */
    public DefaultDictionaryValueStrategy(DictionaryRepository repository) {
        this.repository = repository;
    }

    @Override
    public boolean supports(String type) {
        return DictionaryTypes.USER.equals(type)
                || DictionaryTypes.DEPT.equals(type)
                || DictionaryTypes.ROLE.equals(type);
    }

    @Override
    public Map<Long, Map<Long, String>> listValues(Collection<Long> dictIds, Collection<Long> targetIds) {
        if (dictIds == null || dictIds.isEmpty() || targetIds == null || targetIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return repository.listValues(dictIds, targetIds);
    }

    @Override
    public String getValue(Long dictId, Long targetId) {
        if (dictId == null || targetId == null) {
            return null;
        }
        return repository.findValue(dictId, targetId);
    }

    @Override
    public void save(Long dictId, Long targetId, String value) {
        if (dictId == null || targetId == null) {
            throw new DictionaryException(DictionaryErrors.VALUE_INVALID, "dicts",
                    "dictId and targetId are required");
        }
        repository.upsertValue(dictId, targetId, value, System.currentTimeMillis());
    }

    @Override
    public void delete(Long dictId, Long targetId) {
        if (dictId == null || targetId == null) {
            return;
        }
        repository.deleteValue(dictId, targetId);
    }

    @Override
    public void deleteByDict(Long dictId) {
        if (dictId == null) {
            return;
        }
        repository.deleteValuesByDict(dictId);
    }

    @Override
    public void deleteByTarget(Long targetId) {
        if (targetId == null) {
            return;
        }
        repository.deleteValuesByTarget(targetId);
    }
}
