package com.cu.sso.server.notification.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cu.sso.server.notification.domain.NotificationPluginInstance;
import com.cu.sso.server.notification.repository.NotificationPluginInstanceRepository;
import com.cu.sso.server.notification.repository.mybatis.entity.NotificationPluginInstanceEntity;
import com.cu.sso.server.notification.repository.mybatis.mapper.NotificationPluginInstanceMapper;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * 通知源仓储的 MyBatis-Plus 实现：管理面查询包含禁用实例，
 * 发送解析只返回启用实例；部分唯一索引仍由数据库保证单启用。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Repository
public class MybatisNotificationPluginInstanceRepository implements NotificationPluginInstanceRepository {

    /** 通知源 Mapper。 */
    private final NotificationPluginInstanceMapper mapper;

    public MybatisNotificationPluginInstanceRepository(NotificationPluginInstanceMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<NotificationPluginInstance> findAllIncludingDisabled() {
        return mapper.selectList(Wrappers.<NotificationPluginInstanceEntity>lambdaQuery()
                        .orderByAsc(NotificationPluginInstanceEntity::getNotificationPluginId)
                        .orderByAsc(NotificationPluginInstanceEntity::getName)
                        .orderByAsc(NotificationPluginInstanceEntity::getNotificationPluginInstanceId))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<NotificationPluginInstance> findByInstanceIdIncludingDisabled(
            String notificationPluginInstanceId) {
        return findOne(Wrappers.<NotificationPluginInstanceEntity>lambdaQuery()
                .eq(NotificationPluginInstanceEntity::getNotificationPluginInstanceId,
                        notificationPluginInstanceId));
    }

    @Override
    public Optional<NotificationPluginInstance> findEnabledByPluginId(String notificationPluginId) {
        return findOne(Wrappers.<NotificationPluginInstanceEntity>lambdaQuery()
                .eq(NotificationPluginInstanceEntity::getNotificationPluginId, notificationPluginId)
                .eq(NotificationPluginInstanceEntity::isEnabled, true));
    }

    @Override
    public boolean existsByInstanceId(String notificationPluginInstanceId) {
        return mapper.exists(Wrappers.<NotificationPluginInstanceEntity>lambdaQuery()
                .eq(NotificationPluginInstanceEntity::getNotificationPluginInstanceId,
                        notificationPluginInstanceId));
    }

    @Override
    public void insert(NotificationPluginInstance instance) {
        long now = Instant.now().toEpochMilli();
        NotificationPluginInstanceEntity entity = toEntity(instance);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        mapper.insert(entity);
    }

    @Override
    public void update(NotificationPluginInstance instance) {
        mapper.update(null, Wrappers.<NotificationPluginInstanceEntity>lambdaUpdate()
                .eq(NotificationPluginInstanceEntity::getNotificationPluginInstanceId,
                        instance.getNotificationPluginInstanceId())
                .set(NotificationPluginInstanceEntity::getName, instance.getName())
                .set(NotificationPluginInstanceEntity::getNotificationPluginAttributes,
                        instance.getNotificationPluginAttributes())
                .set(NotificationPluginInstanceEntity::getUpdateTime, Instant.now().toEpochMilli()));
    }

    @Override
    public void updateEnabled(String notificationPluginInstanceId, boolean enabled) {
        mapper.update(null, Wrappers.<NotificationPluginInstanceEntity>lambdaUpdate()
                .eq(NotificationPluginInstanceEntity::getNotificationPluginInstanceId, notificationPluginInstanceId)
                .set(NotificationPluginInstanceEntity::isEnabled, enabled)
                .set(NotificationPluginInstanceEntity::getUpdateTime, Instant.now().toEpochMilli()));
    }

    @Override
    public void deleteByInstanceId(String notificationPluginInstanceId) {
        mapper.delete(Wrappers.<NotificationPluginInstanceEntity>lambdaQuery()
                .eq(NotificationPluginInstanceEntity::getNotificationPluginInstanceId,
                        notificationPluginInstanceId));
    }

    private Optional<NotificationPluginInstance> findOne(
            LambdaQueryWrapper<NotificationPluginInstanceEntity> query) {
        return Optional.ofNullable(mapper.selectOne(query)).map(this::toDomain);
    }

    private NotificationPluginInstance toDomain(NotificationPluginInstanceEntity entity) {
        NotificationPluginInstance instance = new NotificationPluginInstance();
        instance.setId(entity.getId());
        instance.setNotificationPluginInstanceId(entity.getNotificationPluginInstanceId());
        instance.setNotificationPluginId(entity.getNotificationPluginId());
        instance.setName(entity.getName());
        instance.setEnabled(entity.isEnabled());
        instance.setNotificationPluginAttributes(entity.getNotificationPluginAttributes());
        return instance;
    }

    private NotificationPluginInstanceEntity toEntity(NotificationPluginInstance instance) {
        NotificationPluginInstanceEntity entity = new NotificationPluginInstanceEntity();
        entity.setId(instance.getId());
        entity.setNotificationPluginInstanceId(instance.getNotificationPluginInstanceId());
        entity.setNotificationPluginId(instance.getNotificationPluginId());
        entity.setName(instance.getName());
        entity.setEnabled(instance.isEnabled());
        entity.setNotificationPluginAttributes(instance.getNotificationPluginAttributes());
        return entity;
    }
}
