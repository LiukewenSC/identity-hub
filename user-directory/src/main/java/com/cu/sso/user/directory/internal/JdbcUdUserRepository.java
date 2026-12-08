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
final class JdbcUdUserRepository implements UdUserRepository {

    private final JdbcClient jdbcClient;

    JdbcUdUserRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<UdUser> findById(long id) {
        return jdbcClient.sql("SELECT * FROM ud_user WHERE id = :value")
                .param("value", id)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    @Override
    public Optional<UdUser> findByEmployeeNo(String employeeNo) {
        return queryOne("SELECT * FROM ud_user WHERE employee_no = :value", employeeNo);
    }

    @Override
    public Optional<UdUser> findByUsername(String username) {
        return queryOne("SELECT * FROM ud_user WHERE username = :value", username);
    }

    @Override
    public Optional<UdUser> findByEmail(String email) {
        return queryOne("SELECT * FROM ud_user WHERE email = :value", email);
    }

    @Override
    public Optional<UdUser> findByPhone(String phone) {
        return queryOne("SELECT * FROM ud_user WHERE phone = :value", phone);
    }

    private Optional<UdUser> queryOne(String sql, String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        return jdbcClient.sql(sql)
                .param("value", value)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    private UdUser mapRow(ResultSet rs) throws SQLException {
        return new UdUser(
                rs.getLong("id"),
                rs.getString("employee_no"),
                rs.getString("username"),
                rs.getString("name"),
                rs.getString("nick_name"),
                rs.getString("email"),
                rs.getString("phone"),
                rs.getInt("enabled") == 1,
                rs.getInt("locked") == 1,
                rs.getInt("archived") == 1
        );
    }
}
