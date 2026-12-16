package com.cu.identityhub.host.authentication.internal.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.host.authentication.internal.repository.AuthenticationPluginInstanceRepository;
import com.cu.identityhub.host.authentication.internal.entity.AuthenticationPluginInstanceEntity;
import com.cu.identityhub.host.authentication.internal.repository.mybatis.mapper.AuthenticationPluginInstanceMapper;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * 认证源仓储的 MyBatis-Plus 实现：findAll 只返回启用记录并按 display_order 升序，
 * 管理面查询包含禁用记录。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Repository
public class MybatisAuthenticationPluginInstanceRepository implements AuthenticationPluginInstanceRepository {

    /** 认证源 Mapper。 */
    private final AuthenticationPluginInstanceMapper mapper;

    public MybatisAuthenticationPluginInstanceRepository(AuthenticationPluginInstanceMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<AuthenticationPluginInstanceBo> findAll() {
        return mapper.selectList(Wrappers.<AuthenticationPluginInstanceEntity>lambdaQuery()
                        .eq(AuthenticationPluginInstanceEntity::isEnabled, true)
                        .orderByAsc(AuthenticationPluginInstanceEntity::getDisplayOrder))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<AuthenticationPluginInstanceBo> findAllIncludingDisabled() {
        return mapper.selectList(Wrappers.<AuthenticationPluginInstanceEntity>lambdaQuery()
                        .orderByAsc(AuthenticationPluginInstanceEntity::getDisplayOrder)
                        .orderByAsc(AuthenticationPluginInstanceEntity::getName))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<AuthenticationPluginInstanceBo> findByAuthenticationPluginInstanceId(
            String authenticationPluginInstanceId) {
        return findOne(Wrappers.<AuthenticationPluginInstanceEntity>lambdaQuery()
                .eq(AuthenticationPluginInstanceEntity::getAuthenticationPluginInstanceId,
                        authenticationPluginInstanceId));
    }

    @Override
    public void updateAuthPluginAttributes(String authenticationPluginInstanceId, String authPluginAttributes) {
        mapper.update(null, Wrappers.<AuthenticationPluginInstanceEntity>lambdaUpdate()
                .eq(AuthenticationPluginInstanceEntity::getAuthenticationPluginInstanceId,
                        authenticationPluginInstanceId)
                .set(AuthenticationPluginInstanceEntity::getAuthPluginAttributes, authPluginAttributes)
                .set(AuthenticationPluginInstanceEntity::getUpdateTime, Instant.now().toEpochMilli()));
    }

    @Override
    public void insert(AuthenticationPluginInstanceBo instance) {
        long now = Instant.now().toEpochMilli();
        AuthenticationPluginInstanceEntity entity = toEntity(instance);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        mapper.insert(entity);
    }

    @Override
    public void update(AuthenticationPluginInstanceBo instance) {
        mapper.update(null, Wrappers.<AuthenticationPluginInstanceEntity>lambdaUpdate()
                .eq(AuthenticationPluginInstanceEntity::getAuthenticationPluginInstanceId,
                        instance.getAuthenticationPluginInstanceId())
                .set(AuthenticationPluginInstanceEntity::getName, instance.getName())
                .set(AuthenticationPluginInstanceEntity::getSecurityLevel, instance.getSecurityLevel())
                .set(AuthenticationPluginInstanceEntity::isEnabled, instance.isEnabled())
                .set(AuthenticationPluginInstanceEntity::getDisplayOrder, instance.getDisplayOrder())
                .set(AuthenticationPluginInstanceEntity::getAuthPluginAttributes, instance.getAuthPluginAttributes())
                .set(AuthenticationPluginInstanceEntity::getUserFieldMapping, instance.getUserFieldMapping())
                .set(AuthenticationPluginInstanceEntity::getIconFileId, instance.getIconFileId())
                .set(AuthenticationPluginInstanceEntity::getUpdateTime, Instant.now().toEpochMilli()));
    }

    @Override
    public void updateIconFileId(String authenticationPluginInstanceId, Long iconFileId) {
        mapper.update(null, Wrappers.<AuthenticationPluginInstanceEntity>lambdaUpdate()
                .eq(AuthenticationPluginInstanceEntity::getAuthenticationPluginInstanceId,
                        authenticationPluginInstanceId)
                .set(AuthenticationPluginInstanceEntity::getIconFileId, iconFileId)
                .set(AuthenticationPluginInstanceEntity::getUpdateTime, Instant.now().toEpochMilli()));
    }

    @Override
    public void updateEnabled(String authenticationPluginInstanceId, boolean enabled) {
        mapper.update(null, Wrappers.<AuthenticationPluginInstanceEntity>lambdaUpdate()
                .eq(AuthenticationPluginInstanceEntity::getAuthenticationPluginInstanceId,
                        authenticationPluginInstanceId)
                .set(AuthenticationPluginInstanceEntity::isEnabled, enabled)
                .set(AuthenticationPluginInstanceEntity::getUpdateTime, Instant.now().toEpochMilli()));
    }

    @Override
    public void deleteByInstanceId(String authenticationPluginInstanceId) {
        mapper.delete(Wrappers.<AuthenticationPluginInstanceEntity>lambdaQuery()
                .eq(AuthenticationPluginInstanceEntity::getAuthenticationPluginInstanceId,
                        authenticationPluginInstanceId));
    }

    @Override
    public boolean existsByInstanceId(String authenticationPluginInstanceId) {
        return mapper.exists(Wrappers.<AuthenticationPluginInstanceEntity>lambdaQuery()
                .eq(AuthenticationPluginInstanceEntity::getAuthenticationPluginInstanceId,
                        authenticationPluginInstanceId));
    }

    private Optional<AuthenticationPluginInstanceBo> findOne(
            LambdaQueryWrapper<AuthenticationPluginInstanceEntity> query) {
        return Optional.ofNullable(mapper.selectOne(query)).map(this::toDomain);
    }

    private AuthenticationPluginInstanceBo toDomain(AuthenticationPluginInstanceEntity entity) {
        AuthenticationPluginInstanceBo instance = new AuthenticationPluginInstanceBo();
        instance.setId(entity.getId());
        instance.setAuthenticationPluginInstanceId(entity.getAuthenticationPluginInstanceId());
        instance.setAuthenticationPluginId(entity.getAuthenticationPluginId());
        instance.setName(entity.getName());
        instance.setSecurityLevel(entity.getSecurityLevel());
        instance.setEnabled(entity.isEnabled());
        instance.setDisplayOrder(entity.getDisplayOrder());
        instance.setAuthPluginAttributes(entity.getAuthPluginAttributes());
        instance.setUserFieldMapping(entity.getUserFieldMapping());
        instance.setIconFileId(entity.getIconFileId());
        return instance;
    }

    private AuthenticationPluginInstanceEntity toEntity(AuthenticationPluginInstanceBo instance) {
        AuthenticationPluginInstanceEntity entity = new AuthenticationPluginInstanceEntity();
        entity.setId(instance.getId());
        entity.setAuthenticationPluginInstanceId(instance.getAuthenticationPluginInstanceId());
        entity.setAuthenticationPluginId(instance.getAuthenticationPluginId());
        entity.setName(instance.getName());
        entity.setSecurityLevel(instance.getSecurityLevel());
        entity.setEnabled(instance.isEnabled());
        entity.setDisplayOrder(instance.getDisplayOrder());
        entity.setAuthPluginAttributes(instance.getAuthPluginAttributes());
        entity.setUserFieldMapping(instance.getUserFieldMapping());
        entity.setIconFileId(instance.getIconFileId());
        return entity;
    }
}
