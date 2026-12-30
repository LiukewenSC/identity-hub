package com.cu.identityhub.host.dictionary.internal;

import com.cu.identityhub.host.dictionary.CreateDictionaryDefinitionCommand;
import com.cu.identityhub.host.dictionary.DictionaryDefinitionPage;
import com.cu.identityhub.host.dictionary.DictionaryDefinitionQuery;
import com.cu.identityhub.host.dictionary.DictionaryDefinitionService;
import com.cu.identityhub.host.dictionary.DictionaryDefinitionView;
import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;
import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import com.cu.identityhub.host.dictionary.DictionaryOption;
import com.cu.identityhub.host.dictionary.TextCipher;
import com.cu.identityhub.host.dictionary.UpdateDictionaryDefinitionCommand;
import com.cu.identityhub.host.dictionary.DictionaryValueService;
import com.cu.identityhub.host.dictionary.internal.DictionaryValueRules.ValueSpec;
import com.cu.identityhub.host.dictionary.internal.strategy.DictionaryTypeResolver;
import com.cu.identityhub.host.dictionary.internal.repository.DictionaryDefinitionCreate;
import com.cu.identityhub.host.dictionary.internal.repository.DictionaryDefinitionUpdate;
import com.cu.identityhub.host.dictionary.internal.repository.DictionaryRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * 数据字典定义管理默认实现：定义查询、新增、修改与删除级联清值。
 *
 * <p>默认值在持久化前按加密标记处理，查询时解密；修改仅影响后续保存，不回查或改写已有值。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public class DefaultDictionaryDefinitionService implements DictionaryDefinitionService {

    /** 默认分页大小。 */
    private static final int DEFAULT_PAGE_SIZE = 20;

    /** 最大分页大小。 */
    private static final int MAX_PAGE_SIZE = 200;

    /** 数据字典仓储。 */
    private final DictionaryRepository repository;

    /** 数据字典值服务，用于删除定义时按类型清理值。 */
    private final DictionaryValueService valueService;

    /** 文本加解密实现。 */
    private final TextCipher textCipher;

    /** 字典类型展示策略解析组件。 */
    private final DictionaryTypeResolver typeResolver;

    /**
     * 创建定义服务。
     *
     * @param repository   数据字典仓储
     * @param valueService 数据字典值服务
     * @param textCipher   文本加解密实现
     * @param typeResolver 字典类型展示策略解析组件
     */
    public DefaultDictionaryDefinitionService(DictionaryRepository repository,
                                              DictionaryValueService valueService,
                                              TextCipher textCipher,
                                              DictionaryTypeResolver typeResolver) {
        this.repository = repository;
        this.valueService = valueService;
        this.textCipher = textCipher;
        this.typeResolver = typeResolver;
    }

    @Override
    public List<DictionaryDefinitionView> list(String type) {
        String filter = normalizeTypeFilter(type);
        List<DictionaryDefinitionView> definitions = repository.listDefinitions(filter);
        if (definitions == null || definitions.isEmpty()) {
            return List.of();
        }
        return definitions.stream().map(this::decryptView).toList();
    }

    @Override
    public DictionaryDefinitionPage page(DictionaryDefinitionQuery query) {
        String filter = normalizeTypeFilter(query == null ? null : query.type());
        int page = query == null || query.page() == null || query.page() < 1 ? 1 : query.page();
        int size = query == null || query.size() == null || query.size() < 1
                ? DEFAULT_PAGE_SIZE : Math.min(query.size(), MAX_PAGE_SIZE);
        int total = repository.countDefinitions(filter);
        if (total == 0) {
            return new DictionaryDefinitionPage(List.of(), 0, page, size);
        }
        long offset = (long) (page - 1) * size;
        List<DictionaryDefinitionView> items = repository.pageDefinitions(filter, size, offset)
                .stream().map(this::decryptView).toList();
        return new DictionaryDefinitionPage(items, total, page, size);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DictionaryDefinitionView create(CreateDictionaryDefinitionCommand command) {
        if (command == null) {
            throw fieldError("request", "REQUIRED");
        }
        String type = DictionaryValueRules.requireType(command.type());
        if (!valueService.supportsType(type)) {
            throw new DictionaryException(DictionaryErrors.TYPE_UNSUPPORTED, "type", "type: UNSUPPORTED");
        }
        String code = DictionaryValueRules.requireCode(command.code());
        String name = DictionaryValueRules.requireName(command.name());
        String remark = DictionaryValueRules.normalizeRemark(command.remark());
        ValueSpec spec = DictionaryValueRules.normalizeSpec(
                command.valueType(), command.maxLength(), command.maxValue(), command.options());
        String defaultValue = DictionaryValueRules.normalizeDefaultValue(spec, command.defaultValue());
        boolean storageEncrypted = Boolean.TRUE.equals(command.storageEncrypted());
        boolean displayEncrypted = Boolean.TRUE.equals(command.displayEncrypted());
        DictionaryMaskConfig maskConfig = typeResolver.normalizeDisplayConfig(
                type, spec.valueType(), displayEncrypted, command.maskConfig());
        String storedDefault = encryptStored(storageEncrypted, defaultValue);
        if (repository.existsDefinitionCode(type, code, null)) {
            throw duplicateCode();
        }
        long now = System.currentTimeMillis();
        DictionaryDefinitionView inserted;
        try {
            inserted = repository.insertDefinition(new DictionaryDefinitionCreate(
                    type, code, name, spec.valueType(), spec.maxLength(), spec.maxValue(),
                    spec.options(), storageEncrypted, displayEncrypted, maskConfig, storedDefault, remark), now);
        } catch (DuplicateKeyException e) {
            // 先查后插存在竞态窗口，交由唯一键兜底并映射为同一业务错误。
            throw duplicateCode();
        }
        return decryptView(inserted);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DictionaryDefinitionView update(long id, UpdateDictionaryDefinitionCommand command) {
        if (command == null) {
            throw fieldError("request", "REQUIRED");
        }
        DictionaryDefinitionView existingRaw = requireDefinition(id);
        DictionaryDefinitionView existing = decryptView(existingRaw);
        String name = command.name() == null ? existing.name() : DictionaryValueRules.requireName(command.name());
        String remark = command.remark() == null ? existing.remark()
                : DictionaryValueRules.normalizeRemark(command.remark());
        String valueType = DictionaryValueRules.normalizeValueType(existing.valueType());
        Integer maxLength = command.maxLength() != null ? command.maxLength() : existing.maxLength();
        String maxValue = command.maxValue() != null ? command.maxValue() : existing.maxValue();
        List<DictionaryOption> rawOptions = command.options() != null
                ? command.options() : existing.options();
        ValueSpec spec = DictionaryValueRules.normalizeSpec(valueType, maxLength, maxValue, rawOptions);
        String defaultPlain = command.defaultValue() != null
                ? DictionaryValueRules.normalizeDefaultValue(spec, command.defaultValue())
                : DictionaryValueRules.normalizeDefaultValue(spec, existing.defaultValue());
        boolean displayEncrypted = command.displayEncrypted() == null
                ? existing.displayEncrypted() : Boolean.TRUE.equals(command.displayEncrypted());
        DictionaryMaskConfig rawMaskConfig = displayEncrypted
                ? (command.maskConfig() != null ? command.maskConfig() : existing.maskConfig()) : null;
        DictionaryMaskConfig maskConfig = typeResolver.normalizeDisplayConfig(
                existing.type(), spec.valueType(), displayEncrypted, rawMaskConfig);
        String storedDefault = encryptStored(existing.storageEncrypted(), defaultPlain);
        repository.updateDefinition(id, new DictionaryDefinitionUpdate(
                name, remark, spec.maxLength(), spec.maxValue(), spec.options(),
                displayEncrypted, maskConfig, storedDefault),
                System.currentTimeMillis());
        return decryptView(requireDefinition(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(long id) {
        requireDefinition(id);
        valueService.deleteByDefinition(id);
        repository.deleteDefinition(id);
    }

    private DictionaryDefinitionView requireDefinition(long id) {
        return repository.findDefinition(id)
                .orElseThrow(() -> new DictionaryException(
                        DictionaryErrors.DEFINITION_NOT_FOUND, "id", "id: NOT_FOUND"));
    }

    private DictionaryDefinitionView decryptView(DictionaryDefinitionView raw) {
        String plainDefault = decryptStored(raw.storageEncrypted(), raw.defaultValue());
        DictionaryMaskConfig maskConfig = raw.displayEncrypted() ? raw.maskConfig() : null;
        return new DictionaryDefinitionView(
                raw.id(), raw.type(), raw.code(), raw.name(), raw.valueType(),
                raw.maxLength(), raw.maxValue(), raw.options(), raw.storageEncrypted(),
                raw.displayEncrypted(), maskConfig, plainDefault, raw.remark(),
                raw.createdAt(), raw.updatedAt());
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

    private static String normalizeTypeFilter(String type) {
        return DictionaryValueRules.isBlank(type) ? null : Objects.requireNonNull(type).trim();
    }

    private static DictionaryException duplicateCode() {
        return new DictionaryException(DictionaryErrors.DEFINITION_ALREADY_EXISTS,
                "code", "code: ALREADY_EXISTS");
    }

    private static DictionaryException fieldError(String field, String code) {
        return new DictionaryException(DictionaryErrors.INVALID_FIELD, field, field + ": " + code);
    }

    private static DictionaryException cipherFailed(RuntimeException cause) {
        String detail = cause == null ? "cipher operation failed" : "cipher operation failed: "
                + cause.getClass().getSimpleName();
        return new DictionaryException(DictionaryErrors.CIPHER_FAILED, "defaultValue", detail);
    }
}
