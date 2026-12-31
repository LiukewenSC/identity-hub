package com.cu.identityhub.test.support;

import com.cu.identityhub.host.dictionary.DictionaryTypes;
import com.cu.identityhub.host.dictionary.DictionaryValueService;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 测试用内存数据字典值服务：按类型与目标保存完整映射，支持注入替换失败以验证业务域事务回滚。
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class InMemoryDictionaryValueService implements DictionaryValueService {

    /** 类型 -> (targetId -> 字典映射)。 */
    private final Map<String, Map<Long, Map<String, String>>> values = new ConcurrentHashMap<>();

    /** 下一次替换时注入的失败；非空时抛出并在读取后清空。 */
    private volatile RuntimeException nextReplaceFailure;

    /** 新增/普通替换入口调用次数。 */
    private int replaceCount;

    /** 修改路径替换入口调用次数。 */
    private int updateReplaceCount;

    /**
     * 让下一次字典值替换抛出指定异常。
     *
     * @param failure 注入异常
     */
    public void failNextReplace(RuntimeException failure) {
        this.nextReplaceFailure = failure;
    }

    /**
     * 查询内存中保存的映射，便于测试断言。
     *
     * @param type     字典类型
     * @param targetId 目标主键
     * @return 映射副本
     */
    public Map<String, String> storedValues(String type, long targetId) {
        Map<Long, Map<String, String>> byTarget = values.get(type);
        if (byTarget == null) {
            return Map.of();
        }
        return Map.copyOf(byTarget.getOrDefault(targetId, Map.of()));
    }

    @Override
    public boolean supportsType(String type) {
        return DictionaryTypes.USER.equals(type)
                || DictionaryTypes.DEPT.equals(type)
                || DictionaryTypes.ROLE.equals(type);
    }

    @Override
    public void replaceValues(String type, long targetId, Map<String, String> dicts) {
        replaceCount++;
        replace(type, targetId, dicts);
    }

    @Override
    public void replaceValuesOnUpdate(String type, long targetId, Map<String, String> dicts) {
        updateReplaceCount++;
        replace(type, targetId, dicts);
    }

    /**
     * 返回普通替换入口调用次数（新增路径）。
     *
     * @return 调用次数
     */
    public int replaceCount() {
        return replaceCount;
    }

    /**
     * 返回修改路径替换入口调用次数。
     *
     * @return 调用次数
     */
    public int updateReplaceCount() {
        return updateReplaceCount;
    }

    private void replace(String type, long targetId, Map<String, String> dicts) {
        RuntimeException failure = nextReplaceFailure;
        if (failure != null) {
            nextReplaceFailure = null;
            throw failure;
        }
        if (dicts == null) {
            return;
        }
        Map<Long, Map<String, String>> byTarget = values.computeIfAbsent(type, key -> new ConcurrentHashMap<>());
        if (dicts.isEmpty()) {
            byTarget.remove(targetId);
            return;
        }
        byTarget.put(targetId, new LinkedHashMap<>(dicts));
    }

    @Override
    public Map<Long, Map<String, String>> mapValuesByTargets(String type, Collection<Long> targetIds) {
        if (targetIds == null || targetIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Map<String, String>> byTarget = values.get(type);
        if (byTarget == null) {
            return Map.of();
        }
        Map<Long, Map<String, String>> result = new LinkedHashMap<>();
        for (Long targetId : targetIds) {
            if (targetId != null) {
                Map<String, String> found = byTarget.get(targetId);
                if (found != null && !found.isEmpty()) {
                    result.put(targetId, Map.copyOf(found));
                }
            }
        }
        return result;
    }

    @Override
    public void deleteByTarget(String type, long targetId) {
        Map<Long, Map<String, String>> byTarget = values.get(type);
        if (byTarget != null) {
            byTarget.remove(targetId);
        }
    }

    @Override
    public void deleteByDefinition(long definitionId) {
        // 测试替身不感知定义级联清理。
    }
}
