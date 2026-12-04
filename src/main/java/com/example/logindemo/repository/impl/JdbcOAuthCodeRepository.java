package com.example.logindemo.repository.impl;

import com.example.logindemo.model.OAuthCode;
import com.example.logindemo.repository.OAuthCodeRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;

/**
 * OAuth 授权码仓储的 JdbcClient 实现：oauth_code 表的写入，
 * 以及在事务内 SELECT + DELETE 完成的一次性消费。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Repository
public class JdbcOAuthCodeRepository implements OAuthCodeRepository {

    /** JDBC 客户端，直接执行 SQL。 */
    private final JdbcClient jdbcClient;

    public JdbcOAuthCodeRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public void save(OAuthCode code) {
        jdbcClient.sql("""
                INSERT INTO oauth_code (code, client_id, ud_account_uuid, redirect_uri, state,
                    session_id, created_at, expires_at)
                VALUES (:code, :clientId, :udAccountUuid, :redirectUri, :state,
                    :sessionId, :createdAt, :expiresAt)
                """)
                .param("code", code.getCode())
                .param("clientId", code.getClientId())
                .param("udAccountUuid", code.getUdAccountUuid())
                .param("redirectUri", code.getRedirectUri())
                .param("state", code.getState())
                .param("sessionId", code.getSessionId())
                .param("createdAt", code.getCreatedAt())
                .param("expiresAt", code.getExpiresAt())
                .update();
    }

    /**
     * Atomically consume an authorization code: SELECT then DELETE within a transaction.
     * Returns the code data if valid and not expired, empty otherwise.
     */
    @Override
    @Transactional
    public Optional<OAuthCode> consumeCode(String code) {
        long now = Instant.now().getEpochSecond();
        Optional<OAuthCode> result = jdbcClient.sql(
                        "SELECT * FROM oauth_code WHERE code = :code AND expires_at > :now")
                .param("code", code)
                .param("now", now)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();

        if (result.isPresent()) {
            jdbcClient.sql("DELETE FROM oauth_code WHERE code = :code")
                    .param("code", code)
                    .update();
        }
        return result;
    }

    /** 把 oauth_code 行映射为实体。 */
    private OAuthCode mapRow(ResultSet rs) throws SQLException {
        OAuthCode code = new OAuthCode();
        code.setCode(rs.getString("code"));
        code.setClientId(rs.getString("client_id"));
        code.setUdAccountUuid(rs.getString("ud_account_uuid"));
        code.setRedirectUri(rs.getString("redirect_uri"));
        code.setState(rs.getString("state"));
        code.setSessionId(rs.getString("session_id"));
        code.setCreatedAt(rs.getLong("created_at"));
        code.setExpiresAt(rs.getLong("expires_at"));
        return code;
    }
}
