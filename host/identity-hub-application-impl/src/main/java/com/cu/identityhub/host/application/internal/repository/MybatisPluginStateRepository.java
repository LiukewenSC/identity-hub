package com.cu.identityhub.host.application.internal.repository;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cu.identityhub.host.application.internal.entity.PluginStateEntity;
import com.cu.identityhub.host.application.internal.repository.mybatis.mapper.PluginStateMapper;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/**
 * 插件持久状态仓储的 MyBatis-Plus 实现：写入使用 MySQL 原子语义，
 * 读取按键做等值查询，值对仓储保持不透明。
 *
 * @author kewen
 * @since 2026-12-09
 */
@Repository
public class MybatisPluginStateRepository implements PluginStateRepository {

    /** 插件状态 Mapper。 */
    private final PluginStateMapper mapper;

    /** 宿主雪花主键生成器。 */
    private final IdentifierGenerator identifierGenerator;

    public MybatisPluginStateRepository(PluginStateMapper mapper, IdentifierGenerator identifierGenerator) {
        this.mapper = mapper;
        this.identifierGenerator = identifierGenerator;
    }

    /** 按键读取状态值。 */
    @Override
    public Optional<String> findValue(String pluginId, String scope, String stateKey) {
        return Optional.ofNullable(mapper.selectOne(Wrappers.<PluginStateEntity>lambdaQuery()
                        .eq(PluginStateEntity::getPluginId, pluginId)
                        .eq(PluginStateEntity::getStateScope, scope)
                        .eq(PluginStateEntity::getStateKey, stateKey)))
                .map(PluginStateEntity::getStateValue);
    }

    /** 写入或替换状态值；单个 upsert 语句完成，避免先查后写的竞态。 */
    @Override
    public void upsert(String pluginId, String scope, String stateKey, String value) {
        mapper.upsert(entity(pluginId, scope, stateKey, value));
    }

    /** 仅在状态键不存在时写入；INSERT IGNORE 返回 0 表示已有值。 */
    @Override
    public boolean insertIfAbsent(String pluginId, String scope, String stateKey, String value) {
        return mapper.insertIgnore(entity(pluginId, scope, stateKey, value)) > 0;
    }

    /** 以 state_value 作为乐观锁执行替换；返回 false 表示值已被其他实例修改。 */
    @Override
    public boolean compareAndSet(String pluginId, String scope, String stateKey,
                                 String expectedValue, String newValue) {
        // 0 行表示期望值已过期；调用方必须重读状态并重试，不能直接覆盖。
        return mapper.compareAndSet(pluginId, scope, stateKey, expectedValue, newValue,
                Instant.now().toEpochMilli()) > 0;
    }

    private PluginStateEntity entity(String pluginId, String scope, String stateKey, String value) {
        long now = Instant.now().toEpochMilli();
        PluginStateEntity entity = new PluginStateEntity();
        entity.setId(identifierGenerator.nextId(entity).longValue());
        entity.setPluginId(pluginId);
        entity.setStateScope(scope);
        entity.setStateKey(stateKey);
        entity.setStateValue(value);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        return entity;
    }
}
