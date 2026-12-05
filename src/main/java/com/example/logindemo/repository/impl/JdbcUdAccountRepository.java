package com.example.logindemo.repository.impl;

import com.example.logindemo.model.UdAccount;
import com.example.logindemo.repository.UdAccountRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/**
 * 用户账号仓储的 JdbcClient 实现：查询 ud_account 表并支持密码哈希更新。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Repository
public class JdbcUdAccountRepository implements UdAccountRepository {

    /** JDBC 客户端，直接执行 SQL。 */
    private final JdbcClient jdbcClient;

    public JdbcUdAccountRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<UdAccount> findByUsername(String username) {
        return jdbcClient.sql("SELECT * FROM ud_account WHERE username = :username")
                .param("username", username)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    @Override
    public Optional<UdAccount> findByUuid(String uuid) {
        return jdbcClient.sql("SELECT * FROM ud_account WHERE uuid = :uuid")
                .param("uuid", uuid)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    @Override
    public Optional<UdAccount> findByEmail(String email) {
        return jdbcClient.sql("SELECT * FROM ud_account WHERE email = :email")
                .param("email", email)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    @Override
    public Optional<UdAccount> findByPhone(String phone) {
        return jdbcClient.sql("SELECT * FROM ud_account WHERE phone = :phone")
                .param("phone", phone)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    @Override
    public int updatePasswordHash(String uuid, String newHash) {
        return jdbcClient.sql("UPDATE ud_account SET password_hash = :hash WHERE uuid = :uuid")
                .param("hash", newHash)
                .param("uuid", uuid)
                .update();
    }

    /** 把 ud_account 行映射为实体。 */
    private UdAccount mapRow(ResultSet rs) throws SQLException {
        UdAccount account = new UdAccount();
        account.setUuid(rs.getString("uuid"));
        account.setUsername(rs.getString("username"));
        account.setPasswordHash(rs.getString("password_hash"));
        account.setDisplayName(rs.getString("display_name"));
        account.setEmail(rs.getString("email"));
        account.setPhone(rs.getString("phone"));
        account.setEnabled(rs.getInt("enabled") == 1);
        account.setLocked(rs.getInt("locked") == 1);
        account.setArchived(rs.getInt("archived") == 1);
        return account;
    }
}
