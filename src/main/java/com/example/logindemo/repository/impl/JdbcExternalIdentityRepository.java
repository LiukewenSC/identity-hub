package com.example.logindemo.repository.impl;

import com.example.logindemo.model.ExternalIdentity;
import com.example.logindemo.repository.ExternalIdentityRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/**
 * 外部身份绑定的 JDBC 仓储实现。
 *
 * @author kewen
 * @since 2026-12-05
 */
@Repository
public class JdbcExternalIdentityRepository implements ExternalIdentityRepository {

    /** JDBC 客户端，直接执行 SQL。 */
    private final JdbcClient jdbcClient;

    public JdbcExternalIdentityRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 插入外部身份绑定，重复的 auth_id + issuer + sub 由数据库唯一约束拒绝。 */
    @Override
    public void save(ExternalIdentity identity) {
        jdbcClient.sql("""
                INSERT INTO external_identity (id, auth_id, issuer, sub, user_uuid, created_at)
                VALUES (:id, :authId, :issuer, :sub, :userUuid, :createdAt)
                """)
                .param("id", identity.getId())
                .param("authId", identity.getAuthId())
                .param("issuer", identity.getIssuer())
                .param("sub", identity.getSub())
                .param("userUuid", identity.getUserUuid())
                .param("createdAt", identity.getCreatedAt())
                .update();
    }

    /** 按认证源、issuer 与 sub 精确查询绑定，不进行用户名或邮箱兜底匹配。 */
    @Override
    public Optional<ExternalIdentity> findByAuthIdAndIssuerAndSub(String authId, String issuer, String sub) {
        return jdbcClient.sql("""
                SELECT id, auth_id, issuer, sub, user_uuid, created_at
                FROM external_identity
                WHERE auth_id = :authId AND issuer = :issuer AND sub = :sub
                """)
                .param("authId", authId)
                .param("issuer", issuer)
                .param("sub", sub)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    /** 将数据库行映射为外部身份绑定。 */
    private ExternalIdentity mapRow(ResultSet rs) throws SQLException {
        ExternalIdentity identity = new ExternalIdentity();
        identity.setId(rs.getString("id"));
        identity.setAuthId(rs.getString("auth_id"));
        identity.setIssuer(rs.getString("issuer"));
        identity.setSub(rs.getString("sub"));
        identity.setUserUuid(rs.getString("user_uuid"));
        identity.setCreatedAt(rs.getLong("created_at"));
        return identity;
    }
}
