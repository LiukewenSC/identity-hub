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
import com.cu.identityhub.host.dictionary.internal.strategy.DictionaryTypeResolver;
import org.springframework.core.annotation.AnnotationAwareOrderComparator;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 数据字典值服务默认实现：按类型分发存储策略，统一完成定义校验、值规范化、默认值兜底、
 * 相等归一化、落库加解密与展示脱敏。
 *
 * <p>写操作跟随调用方事务，不自行开启事务；存储策略只接触原始字符串，存储加密定义下
 * 策略读写的是密文。普通读取先按存储加密解密并兜底默认值，再按类型策略转换为展示值；
 * 修改路径支持展示加密定义的脱敏值回写保护。</p>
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

    /** 字典类型展示策略解析组件。 */
    private final DictionaryTypeResolver typeResolver;

    /**
     * 创建值服务。
     *
     * @param repository      数据字典仓储
     * @param defaultStrategy 默认值存储策略
     * @param strategies      容器中全部策略（含默认与自定义）
     * @param textCipher      文本加解密实现
     * @param typeResolver    字典类型展示策略解析组件
     */
    public DefaultDictionaryValueService(DictionaryRepository repository,
                                         DefaultDictionaryValueStrategy defaultStrategy,
                                         List<DictionaryValueStrategy> strategies,
                                         TextCipher textCipher,
                                         DictionaryTypeResolver typeResolver) {
        this.repository = repository;
        this.defaultStrategy = defaultStrategy;
        this.textCipher = textCipher;
        this.typeResolver = typeResolver;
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
        replaceValues(type, targetId, dicts, false);
    }

    @Override
    public void replaceValuesOnUpdate(String type, long targetId, Map<String, String> dicts) {
        replaceValues(type, targetId, dicts, true);
    }

    /**
     * 按类型全量替换目标值：修改路径启用展示加密脱敏回写保护，新增路径不启用。
     */
    private void replaceValues(String type, long targetId, Map<String, String> dicts,
                               boolean protectMaskedEcho) {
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

        // 提前读取已有值：既用于全量替换的删除差集，也用于修改路径比较当前生效值的脱敏形态。
        Map<Long, String> existing = loadExistingValues(strategy, targetId, resolvedDefines);
        Map<Long, String> upserts = new LinkedHashMap<>();
        Set<Long> keptDictIds = new LinkedHashSet<>();
        for (Map.Entry<String, String> entry : dicts.entrySet()) {
            String code = entry.getKey();
            if (DictionaryValueRules.isBlank(code)) {
                throw valueInvalid("CODE_REQUIRED");
            }
            ResolvedDefine resolved = definesByCode.get(code);
            if (resolved == null) {
                throw valueInvalid("UNKNOWN_CODE");
            }
            // 修改路径先比较脱敏回写，避免 NUMBER 的脱敏形态（含 *）先触发格式校验失败。
            if (protectMaskedEcho && isMaskedEcho(resolved, existing.get(resolved.define().id()),
                    entry.getValue())) {
                keptDictIds.add(resolved.define().id());
                continue;
            }
            String normalized = DictionaryValueRules.normalizeValue(resolved.spec(), entry.getValue());
            if (normalized == null) {
                continue;
            }
            if (normalized.equals(resolved.defaultValue())) {
                continue;
            }
            String stored = encryptStored(resolved.define().storageEncrypted(), normalized);
            upserts.put(resolved.define().id(), stored);
        }

        for (Map.Entry<Long, String> entry : upserts.entrySet()) {
            strategy.save(entry.getKey(), targetId, entry.getValue());
        }
        for (Long existingDictId : new ArrayList<>(existing.keySet())) {
            if (!upserts.containsKey(existingDictId) && !keptDictIds.contains(existingDictId)) {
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
                String plain = decryptStored(resolved.define().storageEncrypted(), stored);
                String effective = !DictionaryValueRules.isBlank(plain) ? plain : resolved.defaultValue();
                if (!DictionaryValueRules.isBlank(effective)) {
                    values.put(resolved.define().code(), applyDisplayMask(resolved.define(), effective));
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

    private Map<Long, String> loadExistingValues(DictionaryValueStrategy strategy, long targetId,
                                                 List<ResolvedDefine> resolvedDefines) {
        if (resolvedDefines.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> dictIds = resolvedDefines.stream().map(item -> item.define().id()).toList();
        Map<Long, Map<Long, String>> raw =
                strategy.listValues(dictIds, Collections.singletonList(targetId));
        if (raw == null) {
            return Collections.emptyMap();
        }
        Map<Long, String> targetValues = raw.get(targetId);
        return targetValues == null ? Collections.emptyMap() : targetValues;
    }

    /**
     * 判断提交值是否为当前生效值的脱敏回写；仅在修改路径对启用回写保护的定义调用。
     */
    private boolean isMaskedEcho(ResolvedDefine resolved, String currentStored, String submitted) {
        if (DictionaryValueRules.isBlank(submitted)) {
            return false;
        }
        DictionaryDefinitionView define = resolved.define();
        if (typeResolver == null) {
            if (define.displayEncrypted()) {
                throw maskFailed();
            }
            return false;
        }
        if (!typeResolver.protectMaskedEcho(define)) {
            return false;
        }
        String currentPlain = decryptStored(define.storageEncrypted(), currentStored);
        String currentEffective = !DictionaryValueRules.isBlank(currentPlain)
                ? currentPlain : resolved.defaultValue();
        if (DictionaryValueRules.isBlank(currentEffective)) {
            return false;
        }
        String masked = typeResolver.maskForDisplay(define, currentEffective);
        return submitted.equals(masked);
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
            String plainDefault = decryptStored(define.storageEncrypted(), define.defaultValue());
            String normalizedDefault = DictionaryValueRules.normalizeDefaultValue(spec, plainDefault);
            resolved.add(new ResolvedDefine(define, spec, normalizedDefault));
        }
        return resolved;
    }

    private String applyDisplayMask(DictionaryDefinitionView define, String plainValue) {
        if (typeResolver == null) {
            if (define.displayEncrypted()) {
                throw maskFailed();
            }
            return plainValue;
        }
        return typeResolver.maskForDisplay(define, plainValue);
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

    private String encryptStored(boolean storageEncrypted, String plain) {
        if (plain == null || !storageEncrypted) {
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

    private String decryptStored(boolean storageEncrypted, String stored) {
        if (DictionaryValueRules.isBlank(stored)) {
            return null;
        }
        if (!storageEncrypted) {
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

    private static DictionaryException maskFailed() {
        return new DictionaryException(DictionaryErrors.MASK_FAILED, "maskConfig", "mask operation failed");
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
