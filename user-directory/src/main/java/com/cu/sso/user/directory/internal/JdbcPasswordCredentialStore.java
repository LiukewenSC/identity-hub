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

    private final JdbcClient jdbcClient;

    public JdbcPasswordCredentialStore(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<PasswordCredential> findByUserId(long userId) {
        return jdbcClient.sql("""
                        SELECT user_id, password, enabled
                        FROM ud_user_credential
                        WHERE user_id = :value
                        """)
                .param("value", userId)
                .query((rs, rowNum) -> new PasswordCredential(
                        rs.getLong("user_id"),
                        rs.getString("password"),
                        rs.getInt("enabled") == 1))
                .optional();
    }
}
