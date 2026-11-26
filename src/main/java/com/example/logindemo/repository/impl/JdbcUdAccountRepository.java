package com.example.logindemo.repository.impl;

import com.example.logindemo.model.UdAccount;
import com.example.logindemo.repository.UdAccountRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

@Repository
public class JdbcUdAccountRepository implements UdAccountRepository {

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
    public int updatePasswordHash(String uuid, String newHash) {
        return jdbcClient.sql("UPDATE ud_account SET password_hash = :hash WHERE uuid = :uuid")
                .param("hash", newHash)
                .param("uuid", uuid)
                .update();
    }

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
