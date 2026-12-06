package com.cu.sso.user.directory.internal;

import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/**
 * 用户账号仓储的 JdbcClient 实现：只允许 user-directory 内部使用。
 *
 * @author kewen
 * @since 2026-12-06
 */
final class JdbcUdAccountRepository implements UdAccountRepository {

    private final JdbcClient jdbcClient;

    JdbcUdAccountRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<UdAccount> findByUsername(String username) {
        return queryOne("SELECT * FROM ud_account WHERE username = :value", username);
    }

    @Override
    public Optional<UdAccount> findByUuid(String uuid) {
        return queryOne("SELECT * FROM ud_account WHERE uuid = :value", uuid);
    }

    @Override
    public Optional<UdAccount> findByEmail(String email) {
        return queryOne("SELECT * FROM ud_account WHERE email = :value", email);
    }

    @Override
    public Optional<UdAccount> findByPhone(String phone) {
        return queryOne("SELECT * FROM ud_account WHERE phone = :value", phone);
    }

    private Optional<UdAccount> queryOne(String sql, String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        return jdbcClient.sql(sql)
                .param("value", value)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    private UdAccount mapRow(ResultSet rs) throws SQLException {
        return new UdAccount(
                rs.getString("uuid"),
                rs.getString("username"),
                rs.getString("password_hash"),
                rs.getString("display_name"),
                rs.getString("email"),
                rs.getString("phone"),
                rs.getInt("enabled") == 1,
                rs.getInt("locked") == 1,
                rs.getInt("archived") == 1
        );
    }
}
