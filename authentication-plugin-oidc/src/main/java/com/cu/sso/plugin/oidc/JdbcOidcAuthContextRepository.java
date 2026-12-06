package com.cu.sso.plugin.oidc;

import com.cu.sso.plugin.oidc.OidcAuthContext;
import com.cu.sso.plugin.oidc.OidcAuthContextRepository;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;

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
public class JdbcOidcAuthContextRepository implements OidcAuthContextRepository {

    /** JDBC 客户端，直接执行 SQL；连接取自宿主数据源，因此纳入宿主事务。 */
    private final JdbcClient jdbcClient;

    public JdbcOidcAuthContextRepository(DataSource dataSource) {
        this.jdbcClient = JdbcClient.create(dataSource);
    }

    /**
     * 建立插件私有的协议上下文表。
     * 宿主在自身库表初始化完成后调用插件的 initialize，因此外键指向的 auth_trace 已存在。
     */
    @Override
    public void initializeSchema() {
        jdbcClient.sql("""
                CREATE TABLE IF NOT EXISTS oidc_auth_context (
                    trace_id TEXT PRIMARY KEY,
                    state TEXT NOT NULL UNIQUE,
                    nonce TEXT NOT NULL,
                    code_verifier TEXT NOT NULL,
                    created_at INTEGER NOT NULL,
                    expires_at INTEGER NOT NULL,
                    FOREIGN KEY (trace_id) REFERENCES auth_trace(trace_id) ON DELETE CASCADE
                )
                """).update();
        jdbcClient.sql("""
                CREATE INDEX IF NOT EXISTS idx_oidc_auth_context_expires_at
                    ON oidc_auth_context(expires_at)
                """).update();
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
