package com.cu.sso.plugin.sms;

import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/**
 * 短信验证码挑战的 JDBC 仓储实现；连接取自宿主数据源，因此参与宿主事务。
 * 发送次数按挑战行累加，重发同一轨迹会递增 {@code send_count}，
 * 供手机号与实例每日限额统计使用。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class JdbcSmsCodeChallengeRepository implements SmsCodeChallengeRepository {

    private final JdbcClient jdbcClient;

    public JdbcSmsCodeChallengeRepository(DataSource dataSource) {
        this.jdbcClient = JdbcClient.create(dataSource);
    }

    @Override
    public void initializeSchema() {
        jdbcClient.sql("""
                CREATE TABLE IF NOT EXISTS sms_code_challenge (
                    trace_id TEXT PRIMARY KEY,
                    authentication_plugin_instance_id TEXT NOT NULL,
                    phone TEXT NOT NULL,
                    code_salt TEXT NOT NULL,
                    code_hash TEXT NOT NULL,
                    attempts INTEGER NOT NULL DEFAULT 0,
                    created_at INTEGER NOT NULL,
                    expires_at INTEGER NOT NULL,
                    last_sent_at INTEGER NOT NULL,
                    consumed_at INTEGER,
                    send_count INTEGER NOT NULL DEFAULT 1,
                    FOREIGN KEY (trace_id) REFERENCES auth_trace(trace_id) ON DELETE CASCADE
                )
                """).update();
        jdbcClient.sql("""
                CREATE INDEX IF NOT EXISTS idx_sms_code_challenge_instance_phone_last_sent
                    ON sms_code_challenge(authentication_plugin_instance_id, phone, last_sent_at)
                """).update();
        jdbcClient.sql("""
                CREATE INDEX IF NOT EXISTS idx_sms_code_challenge_instance_created_at
                    ON sms_code_challenge(authentication_plugin_instance_id, created_at)
                """).update();
    }

    @Override
    public void saveOrReplace(SmsCodeChallenge challenge) {
        jdbcClient.sql("""
                INSERT INTO sms_code_challenge
                    (trace_id, authentication_plugin_instance_id, phone, code_salt, code_hash, attempts,
                     created_at, expires_at, last_sent_at, consumed_at, send_count)
                VALUES
                    (:traceId, :instanceId, :phone, :codeSalt, :codeHash, :attempts,
                     :createdAt, :expiresAt, :lastSentAt, NULL, 1)
                ON CONFLICT(trace_id) DO UPDATE SET
                    authentication_plugin_instance_id = excluded.authentication_plugin_instance_id,
                    phone = excluded.phone,
                    code_salt = excluded.code_salt,
                    code_hash = excluded.code_hash,
                    attempts = 0,
                    created_at = excluded.created_at,
                    expires_at = excluded.expires_at,
                    last_sent_at = excluded.last_sent_at,
                    consumed_at = NULL,
                    send_count = sms_code_challenge.send_count + 1
                """)
                .param("traceId", challenge.getTraceId())
                .param("instanceId", challenge.getAuthenticationPluginInstanceId())
                .param("phone", challenge.getPhone())
                .param("codeSalt", challenge.getCodeSalt())
                .param("codeHash", challenge.getCodeHash())
                .param("attempts", challenge.getAttempts())
                .param("createdAt", challenge.getCreatedAt())
                .param("expiresAt", challenge.getExpiresAt())
                .param("lastSentAt", challenge.getLastSentAt())
                .update();
    }

    @Override
    public Optional<SmsCodeChallenge> findByTraceId(String traceId) {
        return jdbcClient.sql("""
                SELECT trace_id, authentication_plugin_instance_id, phone, code_salt, code_hash, attempts,
                       created_at, expires_at, last_sent_at, consumed_at
                FROM sms_code_challenge
                WHERE trace_id = :traceId
                """)
                .param("traceId", traceId)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    @Override
    public int incrementAttempts(String traceId, int maxAttempts, long now) {
        return jdbcClient.sql("""
                UPDATE sms_code_challenge
                SET attempts = attempts + 1,
                    consumed_at = CASE
                        WHEN attempts + 1 >= :maxAttempts THEN :now
                        ELSE consumed_at
                    END
                WHERE trace_id = :traceId
                  AND consumed_at IS NULL
                  AND expires_at > :now
                """)
                .param("traceId", traceId)
                .param("maxAttempts", maxAttempts)
                .param("now", now)
                .update();
    }

    @Override
    public int consume(String traceId, long now) {
        return jdbcClient.sql("""
                UPDATE sms_code_challenge
                SET consumed_at = :now
                WHERE trace_id = :traceId
                  AND consumed_at IS NULL
                  AND expires_at > :now
                """)
                .param("traceId", traceId)
                .param("now", now)
                .update();
    }

    @Override
    public void deleteByTraceId(String traceId) {
        jdbcClient.sql("DELETE FROM sms_code_challenge WHERE trace_id = :traceId")
                .param("traceId", traceId)
                .update();
    }

    @Override
    public long latestSentAtByPhone(String phone) {
        return jdbcClient.sql("""
                SELECT COALESCE(MAX(last_sent_at), 0)
                FROM sms_code_challenge
                WHERE phone = :phone
                """)
                .param("phone", phone)
                .query((rs, rowNum) -> rs.getLong(1))
                .single();
    }

    @Override
    public long countByPhoneSince(String authenticationPluginInstanceId, String phone, long since) {
        return jdbcClient.sql("""
                SELECT COALESCE(SUM(send_count), 0)
                FROM sms_code_challenge
                WHERE authentication_plugin_instance_id = :instanceId
                  AND phone = :phone AND created_at >= :since
                """)
                .param("instanceId", authenticationPluginInstanceId)
                .param("phone", phone)
                .param("since", since)
                .query((rs, rowNum) -> rs.getLong(1))
                .single();
    }

    @Override
    public long countSince(String authenticationPluginInstanceId, long since) {
        return jdbcClient.sql("""
                SELECT COALESCE(SUM(send_count), 0)
                FROM sms_code_challenge
                WHERE authentication_plugin_instance_id = :instanceId
                  AND created_at >= :since
                """)
                .param("instanceId", authenticationPluginInstanceId)
                .param("since", since)
                .query((rs, rowNum) -> rs.getLong(1))
                .single();
    }

    private SmsCodeChallenge mapRow(ResultSet rs) throws SQLException {
        SmsCodeChallenge challenge = new SmsCodeChallenge();
        challenge.setTraceId(rs.getString("trace_id"));
        challenge.setAuthenticationPluginInstanceId(rs.getString("authentication_plugin_instance_id"));
        challenge.setPhone(rs.getString("phone"));
        challenge.setCodeSalt(rs.getString("code_salt"));
        challenge.setCodeHash(rs.getString("code_hash"));
        challenge.setAttempts(rs.getInt("attempts"));
        challenge.setCreatedAt(rs.getLong("created_at"));
        challenge.setExpiresAt(rs.getLong("expires_at"));
        challenge.setLastSentAt(rs.getLong("last_sent_at"));
        long consumedAt = rs.getLong("consumed_at");
        challenge.setConsumedAt(rs.wasNull() ? null : consumedAt);
        return challenge;
    }
}
