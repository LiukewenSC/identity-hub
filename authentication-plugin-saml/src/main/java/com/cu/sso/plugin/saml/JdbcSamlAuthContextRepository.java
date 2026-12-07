package com.cu.sso.plugin.saml;

import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;

/**
 * SAML 协议上下文的 JDBC 仓储：使用宿主 DataSource，因此写入纳入宿主事务。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class JdbcSamlAuthContextRepository implements SamlAuthContextRepository {

    private final JdbcClient jdbcClient;

    public JdbcSamlAuthContextRepository(DataSource dataSource) {
        this.jdbcClient = JdbcClient.create(dataSource);
    }

    @Override
    public void initializeSchema() {
        jdbcClient.sql("""
                CREATE TABLE IF NOT EXISTS saml_auth_context (
                    trace_id TEXT PRIMARY KEY,
                    state TEXT NOT NULL UNIQUE,
                    request_id TEXT NOT NULL UNIQUE,
                    created_at INTEGER NOT NULL,
                    expires_at INTEGER NOT NULL,
                    FOREIGN KEY (trace_id) REFERENCES auth_trace(trace_id) ON DELETE CASCADE
                )
                """).update();
        jdbcClient.sql("""
                CREATE INDEX IF NOT EXISTS idx_saml_auth_context_expires_at
                    ON saml_auth_context(expires_at)
                """).update();
    }

    @Override
    public void save(SamlAuthContext context) {
        jdbcClient.sql("""
                INSERT INTO saml_auth_context
                    (trace_id, state, request_id, created_at, expires_at)
                VALUES
                    (:traceId, :state, :requestId, :createdAt, :expiresAt)
                """)
                .param("traceId", context.getTraceId())
                .param("state", context.getState())
                .param("requestId", context.getRequestId())
                .param("createdAt", context.getCreatedAt())
                .param("expiresAt", context.getExpiresAt())
                .update();
    }

    @Override
    public Optional<SamlAuthContext> findByState(String state) {
        long now = Instant.now().getEpochSecond();
        return jdbcClient.sql("""
                SELECT trace_id, state, request_id, created_at, expires_at
                FROM saml_auth_context
                WHERE state = :state AND expires_at > :now
                """)
                .param("state", state)
                .param("now", now)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    @Override
    public int consumeByState(String state) {
        long now = Instant.now().getEpochSecond();
        return jdbcClient.sql("""
                DELETE FROM saml_auth_context
                WHERE state = :state AND expires_at > :now
                """)
                .param("state", state)
                .param("now", now)
                .update();
    }

    @Override
    public void deleteByTraceId(String traceId) {
        jdbcClient.sql("DELETE FROM saml_auth_context WHERE trace_id = :traceId")
                .param("traceId", traceId)
                .update();
    }

    private SamlAuthContext mapRow(ResultSet rs) throws SQLException {
        SamlAuthContext context = new SamlAuthContext();
        context.setTraceId(rs.getString("trace_id"));
        context.setState(rs.getString("state"));
        context.setRequestId(rs.getString("request_id"));
        context.setCreatedAt(rs.getLong("created_at"));
        context.setExpiresAt(rs.getLong("expires_at"));
        return context;
    }
}
