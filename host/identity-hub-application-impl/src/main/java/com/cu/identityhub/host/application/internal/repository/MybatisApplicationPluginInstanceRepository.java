package com.cu.identityhub.host.application.internal.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.application.internal.repository.ApplicationPluginInstanceRepository;
import com.cu.identityhub.host.application.internal.entity.ApplicationPluginInstanceEntity;
import com.cu.identityhub.host.application.internal.repository.mybatis.mapper.ApplicationPluginInstanceMapper;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 应用插件实例仓储的 MyBatis-Plus 实现：实体与领域模型在本类转换，
 * 更新只写调用方指定的列，避免覆盖身份字段。
 *
 * @author kewen
 * @since 2026-12-09
 */
@Repository
public class MybatisApplicationPluginInstanceRepository implements ApplicationPluginInstanceRepository {

    /** 应用实例 Mapper。 */
    private final ApplicationPluginInstanceMapper mapper;

    public MybatisApplicationPluginInstanceRepository(ApplicationPluginInstanceMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<ApplicationPluginInstanceBo> findAllIncludingDisabled() {
        return mapper.selectList(Wrappers.<ApplicationPluginInstanceEntity>lambdaQuery()
                        .orderByAsc(ApplicationPluginInstanceEntity::getName)
                        .orderByAsc(ApplicationPluginInstanceEntity::getId))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<ApplicationPluginInstanceBo> findByApplicationPluginInstanceIdIncludingDisabled(
            String applicationPluginInstanceId) {
        return findOne(Wrappers.<ApplicationPluginInstanceEntity>lambdaQuery()
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginInstanceId, applicationPluginInstanceId));
    }

    @Override
    public List<ApplicationPluginInstanceBo> findByApplicationPluginInstanceIdsIncludingDisabled(
            Collection<String> applicationPluginInstanceIds) {
        // 空集合短路不查库：批量判定在无目标时连一次往返都不应发出（含禁用口径与单查一致）。
        if (applicationPluginInstanceIds == null || applicationPluginInstanceIds.isEmpty()) {
            return List.of();
        }
        return mapper.selectList(Wrappers.<ApplicationPluginInstanceEntity>lambdaQuery()
                        .in(ApplicationPluginInstanceEntity::getApplicationPluginInstanceId,
                                applicationPluginInstanceIds))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<ApplicationPluginInstanceBo> findByApplicationPluginInstanceId(String applicationPluginInstanceId) {
        return findOne(Wrappers.<ApplicationPluginInstanceEntity>lambdaQuery()
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginInstanceId, applicationPluginInstanceId)
                .eq(ApplicationPluginInstanceEntity::isEnabled, true));
    }

    @Override
    public Optional<ApplicationPluginInstanceBo> findByApplicationPluginIdAndKey(String applicationPluginId,
                                                                               String applicationPluginInstanceKey) {
        return findOne(Wrappers.<ApplicationPluginInstanceEntity>lambdaQuery()
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginId, applicationPluginId)
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginInstanceKey, applicationPluginInstanceKey)
                .eq(ApplicationPluginInstanceEntity::isEnabled, true));
    }

    @Override
    public long countBySystemId(long systemId) {
        return mapper.selectCount(Wrappers.<ApplicationPluginInstanceEntity>lambdaQuery()
                .eq(ApplicationPluginInstanceEntity::getSystemId, systemId));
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
    public void insert(ApplicationPluginInstanceBo instance) {
        long now = Instant.now().toEpochMilli();
        ApplicationPluginInstanceEntity entity = toEntity(instance);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        mapper.insert(entity);
    }

    @Override
    public void update(ApplicationPluginInstanceBo instance) {
        long now = Instant.now().toEpochMilli();
        mapper.update(null, Wrappers.<ApplicationPluginInstanceEntity>lambdaUpdate()
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginInstanceId,
                        instance.getApplicationPluginInstanceId())
                .set(ApplicationPluginInstanceEntity::getName, instance.getName())
                .set(ApplicationPluginInstanceEntity::getApplicationPluginAttributes,
                        instance.getApplicationPluginAttributes())
                .set(ApplicationPluginInstanceEntity::getSystemId, instance.getSystemId())
                .set(ApplicationPluginInstanceEntity::getIconFileId, instance.getIconFileId())
                // 第二步开关必须随普通修改一并持久化，否则管理员在管理面关闭它会静默失效；
                // 本更新只写指定列，启停等专用更新路径仍不触碰该列，互不覆盖。
                .set(ApplicationPluginInstanceEntity::isRequireSecondAuth, instance.isRequireSecondAuth())
                .set(ApplicationPluginInstanceEntity::getUpdateTime, now));
    }

    @Override
    public void updateSystemId(String applicationPluginInstanceId, Long systemId) {
        mapper.update(null, Wrappers.<ApplicationPluginInstanceEntity>lambdaUpdate()
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginInstanceId, applicationPluginInstanceId)
                .set(ApplicationPluginInstanceEntity::getSystemId, systemId)
                .set(ApplicationPluginInstanceEntity::getUpdateTime, Instant.now().toEpochMilli()));
    }

    @Override
    public void updateIconFileId(String applicationPluginInstanceId, Long iconFileId) {
        mapper.update(null, Wrappers.<ApplicationPluginInstanceEntity>lambdaUpdate()
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginInstanceId, applicationPluginInstanceId)
                .set(ApplicationPluginInstanceEntity::getIconFileId, iconFileId)
                .set(ApplicationPluginInstanceEntity::getUpdateTime, Instant.now().toEpochMilli()));
    }

    @Override
    public void updateEnabled(String applicationPluginInstanceId, boolean enabled) {
        mapper.update(null, Wrappers.<ApplicationPluginInstanceEntity>lambdaUpdate()
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginInstanceId, applicationPluginInstanceId)
                .set(ApplicationPluginInstanceEntity::isEnabled, enabled)
                .set(ApplicationPluginInstanceEntity::getUpdateTime, Instant.now().toEpochMilli()));
    }

    @Override
    public void deleteByInstanceId(String applicationPluginInstanceId) {
        mapper.delete(Wrappers.<ApplicationPluginInstanceEntity>lambdaQuery()
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginInstanceId, applicationPluginInstanceId));
    }

    @Override
    public void lockInstanceRow(String applicationPluginInstanceId) {
        // 当前读锁定实例行：并发删除在锁上串行，持锁事务提交后后到事务的计数读才建立快照。
        mapper.selectOne(Wrappers.<ApplicationPluginInstanceEntity>lambdaQuery()
                .eq(ApplicationPluginInstanceEntity::getApplicationPluginInstanceId, applicationPluginInstanceId)
                .last("FOR UPDATE"));
    }

    private Optional<ApplicationPluginInstanceBo> findOne(LambdaQueryWrapper<ApplicationPluginInstanceEntity> query) {
        return Optional.ofNullable(mapper.selectOne(query)).map(this::toDomain);
    }

    private ApplicationPluginInstanceBo toDomain(ApplicationPluginInstanceEntity entity) {
        ApplicationPluginInstanceBo instance = new ApplicationPluginInstanceBo();
        instance.setId(entity.getId());
        instance.setApplicationPluginInstanceId(entity.getApplicationPluginInstanceId());
        instance.setApplicationPluginId(entity.getApplicationPluginId());
        instance.setApplicationPluginInstanceKey(entity.getApplicationPluginInstanceKey());
        instance.setName(entity.getName());
        instance.setEnabled(entity.isEnabled());
        instance.setRequireSecondAuth(entity.isRequireSecondAuth());
        instance.setApplicationPluginAttributes(entity.getApplicationPluginAttributes());
        instance.setSystemId(entity.getSystemId());
        instance.setIconFileId(entity.getIconFileId());
        return instance;
    }

    private ApplicationPluginInstanceEntity toEntity(ApplicationPluginInstanceBo instance) {
        ApplicationPluginInstanceEntity entity = new ApplicationPluginInstanceEntity();
        entity.setId(instance.getId());
        entity.setApplicationPluginInstanceId(instance.getApplicationPluginInstanceId());
        entity.setApplicationPluginId(instance.getApplicationPluginId());
        entity.setApplicationPluginInstanceKey(instance.getApplicationPluginInstanceKey());
        entity.setName(instance.getName());
        entity.setEnabled(instance.isEnabled());
        entity.setRequireSecondAuth(instance.isRequireSecondAuth());
        entity.setApplicationPluginAttributes(instance.getApplicationPluginAttributes());
        entity.setSystemId(instance.getSystemId());
        entity.setIconFileId(instance.getIconFileId());
        return entity;
    }
}
