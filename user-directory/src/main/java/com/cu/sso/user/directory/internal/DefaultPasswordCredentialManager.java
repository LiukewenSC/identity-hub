package com.cu.sso.user.directory.internal;

import com.cu.sso.user.directory.PasswordCredentialManager;
import com.cu.sso.user.directory.internal.mapper.UdUserCredentialMapper;
import com.cu.sso.user.directory.internal.mapper.UdUserMapper;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;

/**
 * 密码凭据写入的默认实现：密码只以哈希形式落库，
 * 使用 SQLite upsert 保证单条语句原子写入。
 *
 * @author kewen
 * @since 2026-12-08
 */
public final class DefaultPasswordCredentialManager implements PasswordCredentialManager {

    private final UdUserCredentialMapper credentialMapper;

    private final UdUserMapper userMapper;

    private final PasswordEncoder passwordEncoder;

    public DefaultPasswordCredentialManager(UdUserCredentialMapper credentialMapper,
                                            UdUserMapper userMapper,
                                            PasswordEncoder passwordEncoder) {
        this.credentialMapper = credentialMapper;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void setPassword(long userId, String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalArgumentException("password must not be blank");
        }
        requireUser(userId);
        long now = Instant.now().getEpochSecond();
        credentialMapper.upsertPassword(userId, passwordEncoder.encode(rawPassword), now, now);
    }

    @Override
    public void setEnabled(long userId, boolean enabled) {
        requireUser(userId);
        long now = Instant.now().getEpochSecond();
        credentialMapper.upsertEnabled(userId, enabled, now, now);
    }

    /** 新表没有外键，写入凭据前必须显式确认用户存在。 */
    private void requireUser(long userId) {
        if (userMapper.selectById(userId) == null) {
            throw new IllegalArgumentException("user not found");
        }
    }
}
