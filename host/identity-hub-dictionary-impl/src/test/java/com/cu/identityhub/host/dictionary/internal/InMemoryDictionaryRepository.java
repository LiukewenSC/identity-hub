package com.cu.identityhub.host.dictionary.internal;

import com.cu.identityhub.host.dictionary.DictionaryDefinitionView;
import com.cu.identityhub.host.dictionary.DictionaryOption;
import com.cu.identityhub.host.dictionary.internal.repository.DictionaryDefinitionCreate;
import com.cu.identityhub.host.dictionary.internal.repository.DictionaryDefinitionUpdate;
import com.cu.identityhub.host.dictionary.internal.repository.DictionaryRepository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 测试用内存数据字典仓储：直接保存定义视图与原始字符串值，模拟仓储分页、唯一性与覆盖写语义。
 *
 * @author kewen
 * @since 2026-12-30
 */
final class InMemoryDictionaryRepository implements DictionaryRepository {

    private final List<DictionaryDefinitionView> definitions = new ArrayList<>();
    private final Map<Long, Map<Long, String>> values = new LinkedHashMap<>();
    private long sequence = 1000L;

    @Override
    public List<DictionaryDefinitionView> listDefinitions(String type) {
        return definitions.stream()
                .filter(item -> type == null || type.equals(item.type()))
                .sorted((left, right) -> Long.compare(left.id(), right.id()))
                .toList();
    }

    @Override
    public int countDefinitions(String type) {
        return listDefinitions(type).size();
    }

    @Override
    public List<DictionaryDefinitionView> pageDefinitions(String type, int limit, long offset) {
        List<DictionaryDefinitionView> all = listDefinitions(type);
        if (offset >= all.size()) {
            return List.of();
        }
        int from = (int) offset;
        int to = Math.min(all.size(), from + limit);
        return all.subList(from, to);
    }

    @Override
    public Optional<DictionaryDefinitionView> findDefinition(long id) {
        return definitions.stream().filter(item -> item.id() == id).findFirst();
    }

    @Override
    public boolean existsDefinitionCode(String type, String code, Long excludeId) {
        return definitions.stream().anyMatch(item -> item.type().equals(type)
                && item.code().equals(code)
                && (excludeId == null || item.id() != excludeId));
    }

    @Override
    public DictionaryDefinitionView insertDefinition(DictionaryDefinitionCreate create, long now) {
        long id = ++sequence;
        DictionaryDefinitionView view = new DictionaryDefinitionView(
                id, create.type(), create.code(), create.name(), create.valueType(),
                create.maxLength(), create.maxValue(),
                create.options() == null || create.options().isEmpty() ? null : List.copyOf(create.options()),
                create.storageEncrypted(), create.displayEncrypted(), create.maskConfig(),
                create.defaultValue(), create.remark(), now, now);
        definitions.add(view);
        return view;
    }

    @Override
    public void updateDefinition(long id, DictionaryDefinitionUpdate update, long now) {
        for (int i = 0; i < definitions.size(); i++) {
            DictionaryDefinitionView current = definitions.get(i);
            if (current.id() == id) {
                definitions.set(i, new DictionaryDefinitionView(
                        current.id(), current.type(), current.code(), update.name(), current.valueType(),
                        update.maxLength(), update.maxValue(),
                        update.options() == null || update.options().isEmpty() ? null : List.copyOf(update.options()),
                        current.storageEncrypted(), update.displayEncrypted(), update.maskConfig(),
                        update.defaultValue(), update.remark(), current.createdAt(), now));
                return;
            }
        }
    }

    @Override
    public void deleteDefinition(long id) {
        definitions.removeIf(item -> item.id() == id);
    }

    @Override
    public Map<Long, Map<Long, String>> listValues(Collection<Long> dictIds, Collection<Long> targetIds) {
        Map<Long, Map<Long, String>> result = new LinkedHashMap<>();
        for (Long targetId : targetIds) {
            Map<Long, String> byDict = new LinkedHashMap<>();
            for (Long dictId : dictIds) {
                String value = values.getOrDefault(dictId, Collections.emptyMap()).get(targetId);
                if (value != null) {
                    byDict.put(dictId, value);
                }
            }
            if (!byDict.isEmpty()) {
                result.put(targetId, byDict);
            }
        }
        return result;
    }

    @Override
    public String findValue(long dictId, long targetId) {
        return values.getOrDefault(dictId, Collections.emptyMap()).get(targetId);
    }

    @Override
    public void upsertValue(long dictId, long targetId, String value, long now) {
        values.computeIfAbsent(dictId, key -> new LinkedHashMap<>()).put(targetId, value);
    }

    @Override
    public void deleteValue(long dictId, long targetId) {
        Map<Long, String> byTarget = values.get(dictId);
        if (byTarget != null) {
            byTarget.remove(targetId);
            if (byTarget.isEmpty()) {
                values.remove(dictId);
            }
        }
    }

    @Override
    public void deleteValuesByDict(long dictId) {
        values.remove(dictId);
    }

    @Override
    public void deleteValuesByTarget(long targetId) {
        values.entrySet().removeIf(entry -> {
            entry.getValue().remove(targetId);
            return entry.getValue().isEmpty();
        });
    }

    void clear() {
        definitions.clear();
        values.clear();
    }

    Map<Long, Map<Long, String>> valuesSnapshot() {
        return values;
    }
}
