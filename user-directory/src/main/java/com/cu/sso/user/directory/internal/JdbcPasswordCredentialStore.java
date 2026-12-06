package com.cu.sso.user.directory.internal;

import com.cu.sso.user.directory.PasswordCredential;
import com.cu.sso.user.directory.PasswordCredentialStore;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.Optional;

/**
 * 密码凭据读取的 Jdbc 实现：只返回密码插件校验所需的最小字段。
 *
 * @author kewen
 * @since 2026-12-06
 */
public final class JdbcPasswordCredentialStore implements PasswordCredentialStore {

    private final UdAccountRepository repository;

    public JdbcPasswordCredentialStore(JdbcClient jdbcClient) {
        this.repository = new JdbcUdAccountRepository(jdbcClient);
    }

    @Override
    public Optional<PasswordCredential> findByUserUuid(String userUuid) {
        return repository.findByUuid(userUuid)
                .map(account -> new PasswordCredential(account.getUuid(), account.getPasswordHash()));
    }
}
