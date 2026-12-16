package com.cu.identityhub.host.userdirectory.internal.repository;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cu.identityhub.host.userdirectory.internal.entity.UdSettingEntity;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdSettingMapper;

import java.time.Instant;
import java.util.Optional;

/**
 * ud_setting 通用配置仓储的 MyBatis-Plus 实现，只做键值存取，
 * 同键写入以 MySQL upsert 保留单行语义。
 *
 * @author kewen
 * @since 2026-12-12
 */
public final class MybatisUdSettingRepository implements UdSettingRepository {

    /** 设置 Mapper。 */
    private final UdSettingMapper mapper;

    /** 宿主共享雪花主键生成器（由共享 SnowflakeIdGenerator 派生，与多实例 worker/datacenter 配置一致）。 */
    private final IdentifierGenerator identifierGenerator;

    public MybatisUdSettingRepository(UdSettingMapper mapper, IdentifierGenerator identifierGenerator) {
        this.mapper = mapper;
        this.identifierGenerator = identifierGenerator;
    }

    @Override
    public Optional<String> findValue(String key) {
        return Optional.ofNullable(mapper.selectOne(Wrappers.<UdSettingEntity>lambdaQuery()
                        .eq(UdSettingEntity::getSettingKey, key)))
                .map(UdSettingEntity::getSettingValue);
    }

    @Override
    public void upsertValue(String key, String value) {
        long now = Instant.now().toEpochMilli();
        UdSettingEntity entity = new UdSettingEntity();
        entity.setId(identifierGenerator.nextId(entity).longValue());
        entity.setSettingKey(key);
        entity.setSettingValue(value);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        mapper.upsert(entity);
    }

    @Override
    public void deleteValue(String key) {
        mapper.delete(Wrappers.<UdSettingEntity>lambdaQuery()
                .eq(UdSettingEntity::getSettingKey, key));
    }
}
