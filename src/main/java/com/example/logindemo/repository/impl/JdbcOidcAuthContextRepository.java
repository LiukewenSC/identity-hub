package com.example.logindemo.repository.impl;

import com.example.logindemo.model.OidcAuthContext;
import com.example.logindemo.repository.OidcAuthContextRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;

/**
 * OIDC 协议上下文的 JDBC 仓储实现。
 *
 * @author kewen
 * @since 2026-12-05
 */
@Repository
public class JdbcOidcAuthContextRepository implements OidcAuthContextRepository {

    /** JDBC 客户端，直接执行 SQL。 */
    private final JdbcClient jdbcClient;

    public JdbcOidcAuthContextRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 插入与认证轨迹一对一关联的 OIDC 上下文。 */
    @Override
    public void save(OidcAuthContext context) {
        jdbcClient.sql("""
                INSERT INTO oidc_auth_context
                    (trace_id, state, nonce, code_verifier, created_at, expires_at)
                VALUES
                    (:traceId, :state, :nonce, :codeVerifier, :createdAt, :expiresAt)
                """)
                .param("traceId", context.getTraceId())
                .param("state", context.getState())
                .param("nonce", context.getNonce())
                .param("codeVerifier", context.getCodeVerifier())
                .param("createdAt", context.getCreatedAt())
                .param("expiresAt", context.getExpiresAt())
                .update();
    }

    /** 查询未过期上下文，过期与不存在均返回空。 */
    @Override
    public Optional<OidcAuthContext> findByState(String state) {
        long now = Instant.now().getEpochSecond();
        return jdbcClient.sql("""
                SELECT trace_id, state, nonce, code_verifier, created_at, expires_at
                FROM oidc_auth_context
                WHERE state = :state AND expires_at > :now
                """)
                .param("state", state)
                .param("now", now)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    /** 原子删除未过期上下文，重复回调或并发回调最多一个成功。 */
    @Override
    public int consumeByState(String state) {
        long now = Instant.now().getEpochSecond();
        return jdbcClient.sql("""
                DELETE FROM oidc_auth_context
                WHERE state = :state AND expires_at > :now
                """)
                .param("state", state)
                .param("now", now)
                .update();
    }

    /** 按 traceId 删除上下文，不改变认证轨迹本身。 */
    @Override
    public void deleteByTraceId(String traceId) {
        jdbcClient.sql("DELETE FROM oidc_auth_context WHERE trace_id = :traceId")
                .param("traceId", traceId)
                .update();
    }

    /** 将数据库行映射为 OIDC 协议上下文。 */
    private OidcAuthContext mapRow(ResultSet rs) throws SQLException {
        OidcAuthContext context = new OidcAuthContext();
        context.setTraceId(rs.getString("trace_id"));
        context.setState(rs.getString("state"));
        context.setNonce(rs.getString("nonce"));
        context.setCodeVerifier(rs.getString("code_verifier"));
        context.setCreatedAt(rs.getLong("created_at"));
        context.setExpiresAt(rs.getLong("expires_at"));
        return context;
    }
}
