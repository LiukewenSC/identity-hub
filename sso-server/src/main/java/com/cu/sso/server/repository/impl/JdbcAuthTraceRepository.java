package com.cu.sso.server.repository.impl;

import com.cu.sso.server.model.AuthTrace;
import com.cu.sso.server.model.TraceStatus;
import com.cu.sso.server.repository.AuthTraceRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;

/**
 * 认证轨迹仓储的 JdbcClient 实现：直接操作 auth_trace 表；
 * 认证结果更新与一次性消费都通过带状态条件的 UPDATE 完成。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Repository
public class JdbcAuthTraceRepository implements AuthTraceRepository {

    /** JDBC 客户端，直接执行 SQL。 */
    private final JdbcClient jdbcClient;

    public JdbcAuthTraceRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 插入待认证轨迹；此时尚无用户身份，auth_success 固定为 0。 */
    @Override
    public void save(AuthTrace trace) {
        jdbcClient.sql("""
                INSERT INTO auth_trace (trace_id, authentication_plugin_id, authentication_plugin_instance_uuid, authentication_plugin_instance_id,
                    login_state_id, redirect_uri, status, username, display_name, open_id,
                    user_id, auth_success, created_at, expires_at)
                VALUES (:traceId, :authenticationPluginId, :authenticationPluginInstanceUuid, :authenticationPluginInstanceId,
                    :loginStateId, :redirectUri, :status, :username, :displayName, :openId,
                    :userId, :authSuccess, :createdAt, :expiresAt)
                """)
                .param("traceId", trace.getTraceId())
                .param("authenticationPluginId", trace.getAuthenticationPluginId())
                .param("authenticationPluginInstanceUuid", trace.getAuthenticationPluginInstanceUuid())
                .param("authenticationPluginInstanceId", trace.getAuthenticationPluginInstanceId())
                .param("loginStateId", trace.getLoginStateId())
                .param("redirectUri", trace.getRedirectUri())
                .param("status", trace.getStatus().name())
                .param("username", trace.getUsername())
                .param("displayName", trace.getDisplayName())
                .param("openId", trace.getOpenId())
                .param("userId", trace.getUserId())
                .param("authSuccess", trace.isAuthSuccess() ? 1 : 0)
                .param("createdAt", trace.getCreatedAt())
                .param("expiresAt", trace.getExpiresAt())
                .update();
    }

    /** 只查询未过期轨迹；已消费轨迹在过期前仍可查到，但状态已是 CONSUMED。 */
    @Override
    public Optional<AuthTrace> findById(String traceId) {
        long now = Instant.now().getEpochSecond();
        return jdbcClient.sql("SELECT * FROM auth_trace WHERE trace_id = :id AND expires_at > :now")
                .param("id", traceId)
                .param("now", now)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    /** 仅更新 PENDING 且未过期的轨迹；成功置 AUTHENTICATED，失败回到 PENDING；返回受影响行数。 */
    @Override
    public int updateAuthResult(String traceId, String username, long userId,
                                String displayName, String openId, boolean authSuccess) {
        long now = Instant.now().getEpochSecond();
        // 成功才离开 PENDING；失败记录仍保持 PENDING，便于同一轨迹再次认证。
        String newStatus = authSuccess ? TraceStatus.AUTHENTICATED.name() : TraceStatus.PENDING.name();
        return jdbcClient.sql("""
                UPDATE auth_trace SET username = :username, user_id = :userId,
                    display_name = :displayName, open_id = :openId,
                    auth_success = :authSuccess, status = :newStatus
                WHERE trace_id = :traceId AND status = 'PENDING' AND expires_at > :now
                """)
                .param("username", username)
                .param("userId", userId)
                .param("displayName", displayName)
                .param("openId", openId)
                .param("authSuccess", authSuccess ? 1 : 0)
                .param("newStatus", newStatus)
                .param("traceId", traceId)
                .param("now", now)
                .update();
    }

    /**
     * 原子消费已认证的轨迹：返回受影响行数，仅当状态为 AUTHENTICATED 且未过期时成功。
     */
    @Override
    public int consumeTrace(String traceId) {
        long now = Instant.now().getEpochSecond();
        // 状态条件与 UPDATE 在同一条语句执行，重复请求或并发请求无法重复消费。
        return jdbcClient.sql("""
                UPDATE auth_trace SET status = 'CONSUMED'
                WHERE trace_id = :traceId AND status = 'AUTHENTICATED' AND expires_at > :now
                """)
                .param("traceId", traceId)
                .param("now", now)
                .update();
    }

    /** 按 ID 物理删除认证轨迹。 */
    @Override
    public void deleteById(String traceId) {
        jdbcClient.sql("DELETE FROM auth_trace WHERE trace_id = :id")
                .param("id", traceId)
                .update();
    }

    /** 把 auth_trace 行映射为实体。 */
    private AuthTrace mapRow(ResultSet rs) throws SQLException {
        AuthTrace trace = new AuthTrace();
        trace.setTraceId(rs.getString("trace_id"));
        trace.setAuthenticationPluginId(rs.getString("authentication_plugin_id"));
        trace.setAuthenticationPluginInstanceUuid(rs.getString("authentication_plugin_instance_uuid"));
        trace.setAuthenticationPluginInstanceId(rs.getString("authentication_plugin_instance_id"));
        trace.setLoginStateId(rs.getString("login_state_id"));
        trace.setRedirectUri(rs.getString("redirect_uri"));
        trace.setStatus(TraceStatus.valueOf(rs.getString("status")));
        trace.setUsername(rs.getString("username"));
        trace.setDisplayName(rs.getString("display_name"));
        trace.setOpenId(rs.getString("open_id"));
        trace.setUserId(rs.getObject("user_id") == null ? null : rs.getLong("user_id"));
        trace.setAuthSuccess(rs.getInt("auth_success") == 1);
        trace.setCreatedAt(rs.getLong("created_at"));
        trace.setExpiresAt(rs.getLong("expires_at"));
        return trace;
    }
}
