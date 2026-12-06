package com.cu.sso.user.directory.internal;

import com.cu.sso.user.directory.UserAccountView;
import com.cu.sso.user.directory.UserDirectory;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.Optional;

/**
 * 用户身份目录的 Jdbc 实现：把内部账号实体映射为只读身份视图。
 *
 * @author kewen
 * @since 2026-12-06
 */
public final class JdbcUserDirectory implements UserDirectory {

    private final UdAccountRepository repository;

    public JdbcUserDirectory(JdbcClient jdbcClient) {
        this.repository = new JdbcUdAccountRepository(jdbcClient);
    }

    @Override
    public Optional<UserAccountView> findByUsername(String username) {
        return repository.findByUsername(username).map(this::toView);
    }

    @Override
    public Optional<UserAccountView> findByUuid(String uuid) {
        return repository.findByUuid(uuid).map(this::toView);
    }

    @Override
    public Optional<UserAccountView> findByEmail(String email) {
        return repository.findByEmail(email).map(this::toView);
    }

    @Override
    public Optional<UserAccountView> findByPhone(String phone) {
        return repository.findByPhone(phone).map(this::toView);
    }

    private UserAccountView toView(UdAccount account) {
        return new UserAccountView(
                account.getUuid(),
                account.getUsername(),
                account.getDisplayName(),
                account.getEmail(),
                account.getPhone(),
                account.isEnabled(),
                account.isLocked(),
                account.isArchived()
        );
    }
}
