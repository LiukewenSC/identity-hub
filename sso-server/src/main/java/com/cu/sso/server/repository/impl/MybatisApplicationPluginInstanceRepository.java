package com.cu.sso.server.repository.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cu.sso.server.model.ApplicationPluginInstance;
import com.cu.sso.server.repository.ApplicationPluginInstanceRepository;
import com.cu.sso.server.repository.mybatis.entity.ApplicationPluginInstanceEntity;
import com.cu.sso.server.repository.mybatis.mapper.ApplicationPluginInstanceMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 应用插件实例仓储的 MyBatis-Plus 实现：实体与领域模型在本类转换，
 * 更新只写调用方指定的列，避免覆盖身份字段和默认标记。
 *
 * @author kewen
 * @since 2026-12-09
 */
@Repository
public class MybatisApplicationPluginInstanceRepository implements ApplicationPluginInstanceRepository {

    /** 应用实例 Mapper。 */
    private final ApplicationPluginInstanceMapper mapper;

    /**
     * 创建应用插件实例仓储实现。
     *
     * @param mapper 应用插件实例 Mapper
     */
    public MybatisApplicationPluginInstanceRepository(ApplicationPluginInstanceMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<ApplicationPluginInstance> findAllIncludingDisabled() {
        return mapper.selectList(Wrappers.<ApplicationPluginInstanceEntity>lambdaQuery()
                        .orderByAsc(ApplicationPluginInstanceEntity::getName)
                        .orderByAsc(ApplicationPluginInstanceEntity::getApplicationPluginInstanceUuid))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<ApplicationPluginInstance> findByApplicationPluginInstanceIdIncludingDisabled(
            String applicationPluginInstanceId) {
        return findOne(Wrappers.<ApplicationPluginInstanceEntity>lambdaQuery()
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginInstanceId, applicationPluginInstanceId));
    }

    @Override
    public Optional<ApplicationPluginInstance> findByApplicationPluginInstanceId(String applicationPluginInstanceId) {
        return findOne(Wrappers.<ApplicationPluginInstanceEntity>lambdaQuery()
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginInstanceId, applicationPluginInstanceId)
                .eq(ApplicationPluginInstanceEntity::isEnabled, true));
    }

    @Override
    public Optional<ApplicationPluginInstance> findByApplicationPluginIdAndKey(String applicationPluginId,
                                                                               String applicationPluginInstanceKey) {
        return findOne(Wrappers.<ApplicationPluginInstanceEntity>lambdaQuery()
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginId, applicationPluginId)
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginInstanceKey, applicationPluginInstanceKey)
                .eq(ApplicationPluginInstanceEntity::isEnabled, true));
    }

    @Override
    public Optional<ApplicationPluginInstance> findDefault() {
        return findOne(Wrappers.<ApplicationPluginInstanceEntity>lambdaQuery()
                .eq(ApplicationPluginInstanceEntity::isDefaultApplication, true)
                .eq(ApplicationPluginInstanceEntity::isEnabled, true)
                .orderByAsc(ApplicationPluginInstanceEntity::getName)
                .orderByAsc(ApplicationPluginInstanceEntity::getApplicationPluginInstanceUuid)
                .last("LIMIT 1"));
    }

    @Override
    public boolean existsByApplicationPluginInstanceId(String applicationPluginInstanceId) {
        return mapper.exists(Wrappers.<ApplicationPluginInstanceEntity>lambdaQuery()
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginInstanceId, applicationPluginInstanceId));
    }

    @Override
    public boolean existsByApplicationPluginIdAndKey(String applicationPluginId,
                                                     String applicationPluginInstanceKey) {
        return mapper.exists(Wrappers.<ApplicationPluginInstanceEntity>lambdaQuery()
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginId, applicationPluginId)
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginInstanceKey, applicationPluginInstanceKey));
    }

    @Override
    public void insert(ApplicationPluginInstance instance) {
        mapper.insert(toEntity(instance));
    }

    @Override
    public void update(ApplicationPluginInstance instance) {
        mapper.update(null, Wrappers.<ApplicationPluginInstanceEntity>lambdaUpdate()
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginInstanceUuid,
                        instance.getApplicationPluginInstanceUuid())
                .set(ApplicationPluginInstanceEntity::getName, instance.getName())
                .set(ApplicationPluginInstanceEntity::getApplicationPluginAttributes,
                        instance.getApplicationPluginAttributes()));
    }

    @Override
    public void updateEnabled(String applicationPluginInstanceId, boolean enabled) {
        mapper.update(null, Wrappers.<ApplicationPluginInstanceEntity>lambdaUpdate()
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginInstanceId, applicationPluginInstanceId)
                .set(ApplicationPluginInstanceEntity::isEnabled, enabled));
    }

    @Override
    public void clearDefault() {
        mapper.update(null, Wrappers.<ApplicationPluginInstanceEntity>lambdaUpdate()
                .eq(ApplicationPluginInstanceEntity::isDefaultApplication, true)
                .set(ApplicationPluginInstanceEntity::isDefaultApplication, false));
    }

    @Override
    public void updateDefault(String applicationPluginInstanceId, boolean defaultApplication) {
        mapper.update(null, Wrappers.<ApplicationPluginInstanceEntity>lambdaUpdate()
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginInstanceId, applicationPluginInstanceId)
                .set(ApplicationPluginInstanceEntity::isDefaultApplication, defaultApplication));
    }

    @Override
    public void deleteByInstanceId(String applicationPluginInstanceId) {
        mapper.delete(Wrappers.<ApplicationPluginInstanceEntity>lambdaQuery()
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginInstanceId, applicationPluginInstanceId));
    }

    private Optional<ApplicationPluginInstance> findOne(LambdaQueryWrapper<ApplicationPluginInstanceEntity> query) {
        return Optional.ofNullable(mapper.selectOne(query)).map(this::toDomain);
    }

    private ApplicationPluginInstance toDomain(ApplicationPluginInstanceEntity entity) {
        ApplicationPluginInstance instance = new ApplicationPluginInstance();
        instance.setApplicationPluginInstanceUuid(entity.getApplicationPluginInstanceUuid());
        instance.setApplicationPluginInstanceId(entity.getApplicationPluginInstanceId());
        instance.setApplicationPluginId(entity.getApplicationPluginId());
        instance.setApplicationPluginInstanceKey(entity.getApplicationPluginInstanceKey());
        instance.setName(entity.getName());
        instance.setEnabled(entity.isEnabled());
        instance.setDefault(entity.isDefaultApplication());
        instance.setApplicationPluginAttributes(entity.getApplicationPluginAttributes());
        return instance;
    }

    private ApplicationPluginInstanceEntity toEntity(ApplicationPluginInstance instance) {
        ApplicationPluginInstanceEntity entity = new ApplicationPluginInstanceEntity();
        entity.setApplicationPluginInstanceUuid(instance.getApplicationPluginInstanceUuid());
        entity.setApplicationPluginInstanceId(instance.getApplicationPluginInstanceId());
        entity.setApplicationPluginId(instance.getApplicationPluginId());
        entity.setApplicationPluginInstanceKey(instance.getApplicationPluginInstanceKey());
        entity.setName(instance.getName());
        entity.setEnabled(instance.isEnabled());
        entity.setDefaultApplication(instance.isDefault());
        entity.setApplicationPluginAttributes(instance.getApplicationPluginAttributes());
        return entity;
    }
}
