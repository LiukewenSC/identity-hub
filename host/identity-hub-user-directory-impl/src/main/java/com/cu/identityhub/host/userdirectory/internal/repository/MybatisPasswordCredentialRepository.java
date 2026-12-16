package com.cu.identityhub.host.userdirectory.internal.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.host.userdirectory.PasswordCredential;
import com.cu.identityhub.host.userdirectory.internal.entity.UdUserCredentialEntity;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserCredentialMapper;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserMapper;

import java.time.Instant;
import java.util.Optional;

/**
 * 密码凭据仓储的 MyBatis-Plus 实现：实体只在持久化层内部使用，
 * 向上只返回 PasswordCredential 视图或基本类型。
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class MybatisPasswordCredentialRepository implements PasswordCredentialRepository {

    /** 凭据 Mapper。 */
    private final UdUserCredentialMapper credentialMapper;

    /** 用户 Mapper，用于凭据写入前的用户存在性校验。 */
    private final UdUserMapper userMapper;

    /** 宿主共享雪花生成器（与 MyBatis 主键生成共用同一 worker/datacenter 配置）。 */
    private final SnowflakeIdGenerator idGenerator;

    public MybatisPasswordCredentialRepository(UdUserCredentialMapper credentialMapper,
                                               UdUserMapper userMapper,
                                               SnowflakeIdGenerator idGenerator) {
        this.credentialMapper = credentialMapper;
        this.userMapper = userMapper;
        this.idGenerator = idGenerator;
    }

    @Override
    public Optional<PasswordCredential> findByUserId(long userId) {
        return Optional.ofNullable(credentialMapper.selectOne(Wrappers.<UdUserCredentialEntity>lambdaQuery()
                        .eq(UdUserCredentialEntity::getUserId, userId)))
                .map(entity -> new PasswordCredential(
                        entity.getUserId(),
                        entity.getPassword(),
                        entity.isEnabled(),
                        entity.getPasswordExpiredTime(),
                        entity.getAccountLockedDeadline()));
    }

    @Override
    public boolean userExists(long userId) {
        return userMapper.selectById(userId) != null;
    }

    @Override
    public void upsertPassword(long userId, String passwordHash, Long passwordExpiredTime) {
        long now = Instant.now().toEpochMilli();
        credentialMapper.upsertPassword(idGenerator.nextId(), userId, passwordHash, passwordExpiredTime, now, now);
    }

    @Override
    public void upsertEnabled(long userId, boolean enabled) {
        long now = Instant.now().toEpochMilli();
        credentialMapper.upsertEnabled(idGenerator.nextId(), userId, enabled, now, now);
    }

    @Override
    public void updateAccountLockedDeadline(long userId, Long accountLockedDeadline) {
        credentialMapper.updateAccountLockedDeadline(userId, accountLockedDeadline,
                Instant.now().toEpochMilli());
    }
}
