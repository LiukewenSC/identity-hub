package com.cu.sso.user.directory.internal.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cu.sso.user.directory.PasswordCredential;
import com.cu.sso.user.directory.internal.entity.UdUserCredentialEntity;
import com.cu.sso.user.directory.internal.mapper.UdUserCredentialMapper;
import com.cu.sso.user.directory.internal.mapper.UdUserMapper;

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

    private final UdUserCredentialMapper credentialMapper;

    private final UdUserMapper userMapper;

    /**
     * 创建密码凭据仓储实现。
     *
     * @param credentialMapper 凭据 Mapper
     * @param userMapper       用户 Mapper，用于存在性校验
     */
    public MybatisPasswordCredentialRepository(UdUserCredentialMapper credentialMapper,
                                               UdUserMapper userMapper) {
        this.credentialMapper = credentialMapper;
        this.userMapper = userMapper;
    }

    @Override
    public Optional<PasswordCredential> findByUserId(long userId) {
        return Optional.ofNullable(credentialMapper.selectOne(Wrappers.<UdUserCredentialEntity>lambdaQuery()
                        .eq(UdUserCredentialEntity::getUserId, userId)))
                .map(entity -> new PasswordCredential(
                        entity.getUserId(),
                        entity.getPassword(),
                        entity.isEnabled()));
    }

    @Override
    public boolean userExists(long userId) {
        return userMapper.selectById(userId) != null;
    }

    @Override
    public void upsertPassword(long userId, String passwordHash) {
        long now = Instant.now().getEpochSecond();
        credentialMapper.upsertPassword(userId, passwordHash, now, now);
    }

    @Override
    public void upsertEnabled(long userId, boolean enabled) {
        long now = Instant.now().getEpochSecond();
        credentialMapper.upsertEnabled(userId, enabled, now, now);
    }
}
