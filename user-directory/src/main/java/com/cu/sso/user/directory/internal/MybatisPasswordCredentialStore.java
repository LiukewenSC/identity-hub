package com.cu.sso.user.directory.internal;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cu.sso.user.directory.PasswordCredential;
import com.cu.sso.user.directory.PasswordCredentialStore;
import com.cu.sso.user.directory.internal.entity.UdUserCredentialEntity;
import com.cu.sso.user.directory.internal.mapper.UdUserCredentialMapper;

import java.util.Optional;

/**
 * 密码凭据读取的 MyBatis-Plus 实现：只返回密码插件校验所需的最小字段。
 *
 * @author kewen
 * @since 2026-12-06
 */
public final class MybatisPasswordCredentialStore implements PasswordCredentialStore {

    private final UdUserCredentialMapper mapper;

    public MybatisPasswordCredentialStore(UdUserCredentialMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<PasswordCredential> findByUserId(long userId) {
        return Optional.ofNullable(mapper.selectOne(Wrappers.<UdUserCredentialEntity>lambdaQuery()
                        .eq(UdUserCredentialEntity::getUserId, userId)))
                .map(entity -> new PasswordCredential(
                        entity.getUserId(),
                        entity.getPassword(),
                        entity.isEnabled()));
    }
}
