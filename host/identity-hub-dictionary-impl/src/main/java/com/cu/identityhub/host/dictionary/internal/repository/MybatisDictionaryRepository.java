package com.cu.identityhub.host.dictionary.internal.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cu.identityhub.host.dictionary.DictionaryDefinitionView;
import com.cu.identityhub.host.dictionary.DictionaryOption;
import com.cu.identityhub.host.dictionary.DictionaryValueTypes;
import com.cu.identityhub.host.dictionary.internal.DictionaryMaskConfigCodec;
import com.cu.identityhub.host.dictionary.internal.DictionaryOptionCodec;
import com.cu.identityhub.host.dictionary.internal.entity.DictDefineEntity;
import com.cu.identityhub.host.dictionary.internal.entity.DictValueEntity;
import com.cu.identityhub.host.dictionary.internal.mapper.DictDefineMapper;
import com.cu.identityhub.host.dictionary.internal.mapper.DictValueMapper;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 数据字典仓储的 MyBatis-Plus 实现：实体与选项 JSON 编解码收口在本类，向外只暴露读模型与原始值。
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class MybatisDictionaryRepository implements DictionaryRepository {

    /** 定义 Mapper。 */
    private final DictDefineMapper defineMapper;

    /** 值 Mapper。 */
    private final DictValueMapper valueMapper;

    /** 选项 JSON 编解码器。 */
    private final DictionaryOptionCodec optionCodec;

    /** 展示脱敏规则 JSON 编解码器。 */
    private final DictionaryMaskConfigCodec maskConfigCodec;

    /** 宿主共享雪花主键生成器。 */
    private final IdentifierGenerator identifierGenerator;

    /**
     * 创建仓储。
     *
     * @param defineMapper        定义 Mapper
     * @param valueMapper         值 Mapper
     * @param optionCodec         选项编解码器
     * @param maskConfigCodec     展示脱敏规则编解码器
     * @param identifierGenerator 雪花主键生成器
     */
    public MybatisDictionaryRepository(DictDefineMapper defineMapper, DictValueMapper valueMapper,
                                       DictionaryOptionCodec optionCodec,
                                       DictionaryMaskConfigCodec maskConfigCodec,
                                       IdentifierGenerator identifierGenerator) {
        this.defineMapper = defineMapper;
        this.valueMapper = valueMapper;
        this.optionCodec = optionCodec;
        this.maskConfigCodec = maskConfigCodec;
        this.identifierGenerator = identifierGenerator;
    }

    @Override
    public List<DictionaryDefinitionView> listDefinitions(String type) {
        return defineMapper.selectList(defineQuery(type).orderByAsc(DictDefineEntity::getId))
                .stream().map(this::toView).toList();
    }

    @Override
    public int countDefinitions(String type) {
        Long count = defineMapper.selectCount(defineQuery(type));
        return count == null ? 0 : Math.toIntExact(count);
    }

    @Override
    public List<DictionaryDefinitionView> pageDefinitions(String type, int limit, long offset) {
        LambdaQueryWrapper<DictDefineEntity> wrapper = defineQuery(type)
                .orderByAsc(DictDefineEntity::getId)
                .last("LIMIT " + limit + " OFFSET " + offset);
        return defineMapper.selectList(wrapper).stream().map(this::toView).toList();
    }

    @Override
    public Optional<DictionaryDefinitionView> findDefinition(long id) {
        return Optional.ofNullable(defineMapper.selectById(id)).map(this::toView);
    }

    @Override
    public boolean existsDefinitionCode(String type, String code, Long excludeId) {
        LambdaQueryWrapper<DictDefineEntity> wrapper = Wrappers.<DictDefineEntity>lambdaQuery()
                .eq(DictDefineEntity::getType, type)
                .eq(DictDefineEntity::getCode, code);
        if (excludeId != null) {
            wrapper.ne(DictDefineEntity::getId, excludeId);
        }
        Long count = defineMapper.selectCount(wrapper);
        return count != null && count > 0;
    }

    @Override
    public DictionaryDefinitionView insertDefinition(DictionaryDefinitionCreate create, long now) {
        DictDefineEntity entity = new DictDefineEntity();
        entity.setId(identifierGenerator.nextId(entity).longValue());
        entity.setType(create.type());
        entity.setCode(create.code());
        entity.setName(create.name());
        entity.setValueType(create.valueType());
        entity.setMaxLength(create.maxLength());
        entity.setMaxValue(create.maxValue());
        entity.setListOptions(DictionaryValueTypes.LIST.equals(create.valueType())
                ? optionCodec.serialize(create.options()) : null);
        entity.setStorageEncrypted(create.storageEncrypted());
        entity.setDisplayEncrypted(create.displayEncrypted());
        entity.setMaskConfig(maskConfigCodec.serialize(create.maskConfig()));
        entity.setDefaultValue(create.defaultValue());
        entity.setRemark(create.remark());
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        if (defineMapper.insert(entity) != 1) {
            throw new IllegalStateException("dictionary definition insert failed");
        }
        return toView(entity);
    }

    @Override
    public void updateDefinition(long id, DictionaryDefinitionUpdate update, long now) {
        LambdaUpdateWrapper<DictDefineEntity> wrapper = Wrappers.<DictDefineEntity>lambdaUpdate()
                .eq(DictDefineEntity::getId, id)
                .set(DictDefineEntity::getName, update.name())
                .set(DictDefineEntity::getRemark, update.remark())
                .set(DictDefineEntity::getMaxLength, update.maxLength())
                .set(DictDefineEntity::getMaxValue, update.maxValue())
                .set(DictDefineEntity::getListOptions, optionCodec.serialize(update.options()))
                .set(DictDefineEntity::getDisplayEncrypted, update.displayEncrypted())
                .set(DictDefineEntity::getMaskConfig, maskConfigCodec.serialize(update.maskConfig()))
                .set(DictDefineEntity::getDefaultValue, update.defaultValue())
                .set(DictDefineEntity::getUpdateTime, now);
        defineMapper.update(null, wrapper);
    }

    @Override
    public void deleteDefinition(long id) {
        defineMapper.deleteById(id);
    }

    @Override
    public Map<Long, Map<Long, String>> listValues(Collection<Long> dictIds, Collection<Long> targetIds) {
        if (dictIds == null || dictIds.isEmpty() || targetIds == null || targetIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<DictValueEntity> rows = valueMapper.selectList(Wrappers.<DictValueEntity>lambdaQuery()
                .in(DictValueEntity::getDictId, dictIds)
                .in(DictValueEntity::getTargetId, targetIds));
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Map<Long, String>> result = new LinkedHashMap<>();
        for (DictValueEntity row : rows) {
            if (row == null || row.getDictId() == null || row.getTargetId() == null) {
                continue;
            }
            result.computeIfAbsent(row.getTargetId(), key -> new LinkedHashMap<>())
                    .put(row.getDictId(), row.getTargetValue());
        }
        return Collections.unmodifiableMap(result);
    }

    @Override
    public String findValue(long dictId, long targetId) {
        DictValueEntity row = valueMapper.selectOne(Wrappers.<DictValueEntity>lambdaQuery()
                .eq(DictValueEntity::getDictId, dictId)
                .eq(DictValueEntity::getTargetId, targetId)
                .last("LIMIT 1"));
        return row == null ? null : row.getTargetValue();
    }

    @Override
    public void upsertValue(long dictId, long targetId, String value, long now) {
        DictValueEntity entity = new DictValueEntity();
        entity.setId(identifierGenerator.nextId(entity).longValue());
        entity.setDictId(dictId);
        entity.setTargetId(targetId);
        entity.setTargetValue(value);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        valueMapper.upsert(entity);
    }

    @Override
    public void deleteValue(long dictId, long targetId) {
        valueMapper.delete(Wrappers.<DictValueEntity>lambdaQuery()
                .eq(DictValueEntity::getDictId, dictId)
                .eq(DictValueEntity::getTargetId, targetId));
    }

    @Override
    public void deleteValuesByDict(long dictId) {
        valueMapper.delete(Wrappers.<DictValueEntity>lambdaQuery()
                .eq(DictValueEntity::getDictId, dictId));
    }

    @Override
    public void deleteValuesByTarget(long targetId) {
        valueMapper.delete(Wrappers.<DictValueEntity>lambdaQuery()
                .eq(DictValueEntity::getTargetId, targetId));
    }

    private static LambdaQueryWrapper<DictDefineEntity> defineQuery(String type) {
        LambdaQueryWrapper<DictDefineEntity> wrapper = Wrappers.lambdaQuery();
        if (type != null) {
            wrapper.eq(DictDefineEntity::getType, type);
        }
        return wrapper;
    }

    private DictionaryDefinitionView toView(DictDefineEntity entity) {
        String valueType = entity.getValueType();
        List<DictionaryOption> options = DictionaryValueTypes.LIST.equals(valueType)
                ? optionCodec.deserialize(entity.getListOptions()) : null;
        return new DictionaryDefinitionView(
                entity.getId(),
                entity.getType(),
                entity.getCode(),
                entity.getName(),
                valueType,
                entity.getMaxLength(),
                entity.getMaxValue(),
                options,
                Boolean.TRUE.equals(entity.getStorageEncrypted()),
                Boolean.TRUE.equals(entity.getDisplayEncrypted()),
                maskConfigCodec.deserialize(entity.getMaskConfig()),
                entity.getDefaultValue(),
                entity.getRemark(),
                entity.getCreateTime(),
                entity.getUpdateTime());
    }
}
