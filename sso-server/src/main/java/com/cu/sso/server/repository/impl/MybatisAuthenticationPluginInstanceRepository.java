package com.cu.sso.server.repository.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cu.sso.server.model.AuthenticationPluginInstance;
import com.cu.sso.server.repository.AuthenticationPluginInstanceRepository;
import com.cu.sso.server.repository.mybatis.entity.AuthenticationPluginInstanceEntity;
import com.cu.sso.server.repository.mybatis.mapper.AuthenticationPluginInstanceMapper;
import org.springframework.stereotype.Repository;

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

    /**
     * 创建认证源仓储实现。
     *
     * @param mapper 认证源实例 Mapper
     */
    public MybatisAuthenticationPluginInstanceRepository(AuthenticationPluginInstanceMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<AuthenticationPluginInstance> findAll() {
        return mapper.selectList(Wrappers.<AuthenticationPluginInstanceEntity>lambdaQuery()
                        .eq(AuthenticationPluginInstanceEntity::isEnabled, true)
                        .orderByAsc(AuthenticationPluginInstanceEntity::getDisplayOrder))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<AuthenticationPluginInstance> findAllIncludingDisabled() {
        return mapper.selectList(Wrappers.<AuthenticationPluginInstanceEntity>lambdaQuery()
                        .orderByAsc(AuthenticationPluginInstanceEntity::getDisplayOrder)
                        .orderByAsc(AuthenticationPluginInstanceEntity::getName))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<AuthenticationPluginInstance> findByAuthenticationPluginInstanceId(
            String authenticationPluginInstanceId) {
        return findOne(Wrappers.<AuthenticationPluginInstanceEntity>lambdaQuery()
                .eq(AuthenticationPluginInstanceEntity::getAuthenticationPluginInstanceId,
                        authenticationPluginInstanceId));
    }

    @Override
    public Optional<AuthenticationPluginInstance> findByAuthenticationPluginInstanceUuid(
            String authenticationPluginInstanceUuid) {
        return findOne(Wrappers.<AuthenticationPluginInstanceEntity>lambdaQuery()
                .eq(AuthenticationPluginInstanceEntity::getAuthenticationPluginInstanceUuid,
                        authenticationPluginInstanceUuid));
    }

    @Override
    public void updateAuthPluginAttributes(String authenticationPluginInstanceId, String authPluginAttributes) {
        mapper.update(null, Wrappers.<AuthenticationPluginInstanceEntity>lambdaUpdate()
                .eq(AuthenticationPluginInstanceEntity::getAuthenticationPluginInstanceId,
                        authenticationPluginInstanceId)
                .set(AuthenticationPluginInstanceEntity::getAuthPluginAttributes, authPluginAttributes));
    }

    @Override
    public void insert(AuthenticationPluginInstance instance) {
        mapper.insert(toEntity(instance));
    }

    @Override
    public void update(AuthenticationPluginInstance instance) {
        mapper.update(null, Wrappers.<AuthenticationPluginInstanceEntity>lambdaUpdate()
                .eq(AuthenticationPluginInstanceEntity::getAuthenticationPluginInstanceUuid,
                        instance.getAuthenticationPluginInstanceUuid())
                .set(AuthenticationPluginInstanceEntity::getName, instance.getName())
                .set(AuthenticationPluginInstanceEntity::getSecurityLevel, instance.getSecurityLevel())
                .set(AuthenticationPluginInstanceEntity::isEnabled, instance.isEnabled())
                .set(AuthenticationPluginInstanceEntity::getDisplayOrder, instance.getDisplayOrder())
                .set(AuthenticationPluginInstanceEntity::getAuthPluginAttributes, instance.getAuthPluginAttributes())
                .set(AuthenticationPluginInstanceEntity::getUserFieldMapping, instance.getUserFieldMapping()));
    }

    @Override
    public void updateEnabled(String authenticationPluginInstanceId, boolean enabled) {
        mapper.update(null, Wrappers.<AuthenticationPluginInstanceEntity>lambdaUpdate()
                .eq(AuthenticationPluginInstanceEntity::getAuthenticationPluginInstanceId,
                        authenticationPluginInstanceId)
                .set(AuthenticationPluginInstanceEntity::isEnabled, enabled));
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

    private Optional<AuthenticationPluginInstance> findOne(
            LambdaQueryWrapper<AuthenticationPluginInstanceEntity> query) {
        return Optional.ofNullable(mapper.selectOne(query)).map(this::toDomain);
    }

    private AuthenticationPluginInstance toDomain(AuthenticationPluginInstanceEntity entity) {
        AuthenticationPluginInstance instance = new AuthenticationPluginInstance();
        instance.setAuthenticationPluginInstanceUuid(entity.getAuthenticationPluginInstanceUuid());
        instance.setAuthenticationPluginInstanceId(entity.getAuthenticationPluginInstanceId());
        instance.setAuthenticationPluginId(entity.getAuthenticationPluginId());
        instance.setName(entity.getName());
        instance.setSecurityLevel(entity.getSecurityLevel());
        instance.setEnabled(entity.isEnabled());
        instance.setDisplayOrder(entity.getDisplayOrder());
        instance.setAuthPluginAttributes(entity.getAuthPluginAttributes());
        instance.setUserFieldMapping(entity.getUserFieldMapping());
        return instance;
    }

    private AuthenticationPluginInstanceEntity toEntity(AuthenticationPluginInstance instance) {
        AuthenticationPluginInstanceEntity entity = new AuthenticationPluginInstanceEntity();
        entity.setAuthenticationPluginInstanceUuid(instance.getAuthenticationPluginInstanceUuid());
        entity.setAuthenticationPluginInstanceId(instance.getAuthenticationPluginInstanceId());
        entity.setAuthenticationPluginId(instance.getAuthenticationPluginId());
        entity.setName(instance.getName());
        entity.setSecurityLevel(instance.getSecurityLevel());
        entity.setEnabled(instance.isEnabled());
        entity.setDisplayOrder(instance.getDisplayOrder());
        entity.setAuthPluginAttributes(instance.getAuthPluginAttributes());
        entity.setUserFieldMapping(instance.getUserFieldMapping());
        return entity;
    }
}
