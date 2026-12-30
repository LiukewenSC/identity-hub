package com.cu.identityhub.host.dictionary.internal;

import com.cu.identityhub.host.dictionary.DictionaryDefinitionView;
import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;
import com.cu.identityhub.host.dictionary.DictionaryOption;
import com.cu.identityhub.host.dictionary.DictionaryValueService;
import com.cu.identityhub.host.dictionary.DictionaryValueStrategy;
import com.cu.identityhub.host.dictionary.TextCipher;
import com.cu.identityhub.host.dictionary.internal.DictionaryValueRules.ValueSpec;
import com.cu.identityhub.host.dictionary.internal.repository.DictionaryRepository;
import org.springframework.core.annotation.AnnotationAwareOrderComparator;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 数据字典值服务默认实现：按类型分发存储策略，统一完成定义校验、值规范化、默认值兜底、
 * 相等归一化与落库加解密。
 *
 * <p>写操作跟随调用方事务，不自行开启新事务；存储策略只接触原始字符串，加密定义下
 * 策略读写的是密文。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class DefaultDictionaryValueService implements DictionaryValueService {

    /** 数据字典仓储。 */
    private final DictionaryRepository repository;

    /** 默认值存储策略。 */
    private final DefaultDictionaryValueStrategy defaultStrategy;

    /** 宿主自定义策略，已按优先级排序且不含默认策略。 */
    private final List<DictionaryValueStrategy> customStrategies;

    /** 文本加解密实现。 */
    private final TextCipher textCipher;

    /**
     * 创建值服务。
     *
     * @param repository      数据字典仓储
     * @param defaultStrategy 默认值存储策略
     * @param strategies      容器中全部策略（含默认与自定义）
     * @param textCipher      文本加解密实现
     */
    public DefaultDictionaryValueService(DictionaryRepository repository,
                                         DefaultDictionaryValueStrategy defaultStrategy,
                                         List<DictionaryValueStrategy> strategies,
                                         TextCipher textCipher) {
        this.repository = repository;
        this.defaultStrategy = defaultStrategy;
        this.textCipher = textCipher;
        List<DictionaryValueStrategy> customs = new ArrayList<>();
        if (strategies != null) {
            for (DictionaryValueStrategy strategy : strategies) {
                if (strategy != null && strategy != defaultStrategy) {
                    customs.add(strategy);
                }
            }
        }
        AnnotationAwareOrderComparator.sort(customs);
        this.customStrategies = Collections.unmodifiableList(customs);
    }

    @Override
    public boolean supportsType(String type) {
        if (DictionaryValueRules.isBlank(type)) {
            return false;
        }
        return resolveStrategyOrNull(type.trim()) != null;
    }

    @Override
    public void replaceValues(String type, long targetId, Map<String, String> dicts) {
        if (dicts == null) {
            return;
        }
        String normalizedType = requireType(type);
        DictionaryValueStrategy strategy = requireStrategy(normalizedType);
        List<ResolvedDefine> resolvedDefines = resolveDefinitions(normalizedType);
        Map<String, ResolvedDefine> definesByCode = new LinkedHashMap<>();
        for (ResolvedDefine resolved : resolvedDefines) {
            definesByCode.put(resolved.define().code(), resolved);
        }

        Map<Long, String> upserts = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : dicts.entrySet()) {
            String code = entry.getKey();
            if (DictionaryValueRules.isBlank(code)) {
                throw valueInvalid("CODE_REQUIRED");
            }
            ResolvedDefine resolved = definesByCode.get(code);
            if (resolved == null) {
                throw valueInvalid("UNKNOWN_CODE");
            }
            String normalized = DictionaryValueRules.normalizeValue(resolved.spec(), entry.getValue());
            if (normalized == null) {
                continue;
            }
            if (normalized.equals(resolved.defaultValue())) {
                continue;
            }
            String stored = encryptStored(resolved.define().encrypted(), normalized);
            upserts.put(resolved.define().id(), stored);
        }

        Map<Long, String> existing = Collections.emptyMap();
        if (!resolvedDefines.isEmpty()) {
            List<Long> dictIds = resolvedDefines.stream().map(item -> item.define().id()).toList();
            Map<Long, Map<Long, String>> raw =
                    strategy.listValues(dictIds, Collections.singletonList(targetId));
            if (raw != null) {
                Map<Long, String> targetValues = raw.get(targetId);
                if (targetValues != null) {
                    existing = targetValues;
                }
            }
        }

        for (Map.Entry<Long, String> entry : upserts.entrySet()) {
            strategy.save(entry.getKey(), targetId, entry.getValue());
        }
        for (Long existingDictId : new ArrayList<>(existing.keySet())) {
            if (!upserts.containsKey(existingDictId)) {
                strategy.delete(existingDictId, targetId);
            }
        }
    }

    @Override
    public Map<Long, Map<String, String>> mapValuesByTargets(String type, Collection<Long> targetIds) {
        if (targetIds == null || targetIds.isEmpty()) {
            return Collections.emptyMap();
        }
        String normalizedType = requireType(type);
        List<ResolvedDefine> resolvedDefines = resolveDefinitions(normalizedType);
        if (resolvedDefines.isEmpty()) {
            return Collections.emptyMap();
        }
        DictionaryValueStrategy strategy = requireStrategy(normalizedType);
        LinkedHashSet<Long> distinctTargets = new LinkedHashSet<>();
        for (Long targetId : targetIds) {
            if (targetId != null) {
                distinctTargets.add(targetId);
            }
        }
        if (distinctTargets.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> dictIds = resolvedDefines.stream().map(item -> item.define().id()).toList();
        Map<Long, Map<Long, String>> raw = strategy.listValues(dictIds, distinctTargets);
        if (raw == null) {
            raw = Collections.emptyMap();
        }
        Map<Long, Map<String, String>> result = new LinkedHashMap<>();
        for (Long targetId : distinctTargets) {
            Map<Long, String> storedByDict = raw.get(targetId);
            Map<String, String> values = new LinkedHashMap<>();
            for (ResolvedDefine resolved : resolvedDefines) {
                String stored = storedByDict == null ? null : storedByDict.get(resolved.define().id());
                String plain = decryptStored(resolved.define().encrypted(), stored);
                String effective = !DictionaryValueRules.isBlank(plain) ? plain : resolved.defaultValue();
                if (!DictionaryValueRules.isBlank(effective)) {
                    values.put(resolved.define().code(), effective);
                }
            }
            if (!values.isEmpty()) {
                result.put(targetId, Collections.unmodifiableMap(values));
            }
        }
        return Collections.unmodifiableMap(result);
    }

    @Override
    public void deleteByTarget(String type, long targetId) {
        String normalizedType = requireType(type);
        requireStrategy(normalizedType).deleteByTarget(targetId);
    }

    @Override
    public void deleteByDefinition(long definitionId) {
        DictionaryDefinitionView define = repository.findDefinition(definitionId).orElse(null);
        if (define == null) {
            return;
        }
        requireStrategy(requireType(define.type())).deleteByDict(definitionId);
    }

    private List<ResolvedDefine> resolveDefinitions(String type) {
        List<DictionaryDefinitionView> defines = repository.listDefinitions(type);
        if (defines == null || defines.isEmpty()) {
            return List.of();
        }
        List<ResolvedDefine> resolved = new ArrayList<>(defines.size());
        for (DictionaryDefinitionView define : defines) {
            List<DictionaryOption> options = define.options() == null ? List.of() : define.options();
            ValueSpec spec = DictionaryValueRules.normalizeSpec(
                    define.valueType(), define.maxLength(), define.maxValue(), options);
            String plainDefault = decryptStored(define.encrypted(), define.defaultValue());
            String normalizedDefault = DictionaryValueRules.normalizeDefaultValue(spec, plainDefault);
            resolved.add(new ResolvedDefine(define, spec, normalizedDefault));
        }
        return resolved;
    }

    private DictionaryValueStrategy resolveStrategyOrNull(String type) {
        for (DictionaryValueStrategy strategy : customStrategies) {
            if (strategy.supports(type)) {
                return strategy;
            }
        }
        if (defaultStrategy != null && defaultStrategy.supports(type)) {
            return defaultStrategy;
        }
        return null;
    }

    private String requireType(String type) {
        if (DictionaryValueRules.isBlank(type)) {
            throw new DictionaryException(DictionaryErrors.TYPE_UNSUPPORTED, "type", "type: UNSUPPORTED");
        }
        return type.trim();
    }

    private DictionaryValueStrategy requireStrategy(String type) {
        DictionaryValueStrategy strategy = resolveStrategyOrNull(type);
        if (strategy == null) {
            throw new DictionaryException(DictionaryErrors.TYPE_UNSUPPORTED, "type", "type: UNSUPPORTED");
        }
        return strategy;
    }

    private String encryptStored(boolean encrypted, String plain) {
        if (plain == null || !encrypted) {
            return plain;
        }
        try {
            String ciphertext = textCipher.encrypt(plain);
            if (ciphertext == null || ciphertext.isEmpty()) {
                throw cipherFailed(null);
            }
            return ciphertext;
        } catch (DictionaryException e) {
            throw e;
        } catch (RuntimeException e) {
            throw cipherFailed(e);
        }
    }

    private String decryptStored(boolean encrypted, String stored) {
        if (DictionaryValueRules.isBlank(stored)) {
            return null;
        }
        if (!encrypted) {
            return stored;
        }
        try {
            String plain = textCipher.decrypt(stored);
            if (plain == null) {
                throw cipherFailed(null);
            }
            return plain;
        } catch (DictionaryException e) {
            throw e;
        } catch (RuntimeException e) {
            throw cipherFailed(e);
        }
    }

    private static DictionaryException cipherFailed(RuntimeException cause) {
        String detail = cause == null ? "cipher operation failed" : "cipher operation failed: "
                + cause.getClass().getSimpleName();
        return new DictionaryException(DictionaryErrors.CIPHER_FAILED, "dicts", detail);
    }

    private static DictionaryException valueInvalid(String code) {
        return new DictionaryException(DictionaryErrors.VALUE_INVALID, "dicts", "dicts: " + code);
    }

    private record ResolvedDefine(DictionaryDefinitionView define, ValueSpec spec, String defaultValue) {
    }
}
