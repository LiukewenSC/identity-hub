package com.cu.sso.plugin.email;

import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/**
 * 邮箱验证码挑战的 JDBC 仓储实现；连接取自宿主数据源，因此参与宿主事务。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class JdbcEmailCodeChallengeRepository implements EmailCodeChallengeRepository {

    private final JdbcClient jdbcClient;

    public JdbcEmailCodeChallengeRepository(DataSource dataSource) {
        this.jdbcClient = JdbcClient.create(dataSource);
    }

    @Override
    public void initializeSchema() {
        jdbcClient.sql("""
                CREATE TABLE IF NOT EXISTS email_code_challenge (
                    trace_id TEXT PRIMARY KEY,
                    email TEXT NOT NULL,
                    code_salt TEXT NOT NULL,
                    code_hash TEXT NOT NULL,
                    attempts INTEGER NOT NULL DEFAULT 0,
                    created_at INTEGER NOT NULL,
                    expires_at INTEGER NOT NULL,
                    last_sent_at INTEGER NOT NULL,
                    consumed_at INTEGER,
                    FOREIGN KEY (trace_id) REFERENCES auth_trace(trace_id) ON DELETE CASCADE
                )
                """).update();
        jdbcClient.sql("""
                CREATE INDEX IF NOT EXISTS idx_email_code_challenge_email_last_sent
                    ON email_code_challenge(email, last_sent_at)
                """).update();
    }

    @Override
    public void saveOrReplace(EmailCodeChallenge challenge) {
        jdbcClient.sql("""
                INSERT INTO email_code_challenge
                    (trace_id, email, code_salt, code_hash, attempts,
                     created_at, expires_at, last_sent_at, consumed_at)
                VALUES
                    (:traceId, :email, :codeSalt, :codeHash, :attempts,
                     :createdAt, :expiresAt, :lastSentAt, NULL)
                ON CONFLICT(trace_id) DO UPDATE SET
                    email = excluded.email,
                    code_salt = excluded.code_salt,
                    code_hash = excluded.code_hash,
                    attempts = 0,
                    created_at = excluded.created_at,
                    expires_at = excluded.expires_at,
                    last_sent_at = excluded.last_sent_at,
                    consumed_at = NULL
                """)
                .param("traceId", challenge.getTraceId())
                .param("email", challenge.getEmail())
                .param("codeSalt", challenge.getCodeSalt())
                .param("codeHash", challenge.getCodeHash())
                .param("attempts", challenge.getAttempts())
                .param("createdAt", challenge.getCreatedAt())
                .param("expiresAt", challenge.getExpiresAt())
                .param("lastSentAt", challenge.getLastSentAt())
                .update();
    }

    @Override
    public Optional<EmailCodeChallenge> findByTraceId(String traceId) {
        return jdbcClient.sql("""
                SELECT trace_id, email, code_salt, code_hash, attempts,
                       created_at, expires_at, last_sent_at, consumed_at
                FROM email_code_challenge
                WHERE trace_id = :traceId
                """)
                .param("traceId", traceId)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    @Override
    public int incrementAttempts(String traceId, int maxAttempts, long now) {
        return jdbcClient.sql("""
                UPDATE email_code_challenge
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
                UPDATE email_code_challenge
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
        jdbcClient.sql("DELETE FROM email_code_challenge WHERE trace_id = :traceId")
                .param("traceId", traceId)
                .update();
    }

    private EmailCodeChallenge mapRow(ResultSet rs) throws SQLException {
        EmailCodeChallenge challenge = new EmailCodeChallenge();
        challenge.setTraceId(rs.getString("trace_id"));
        challenge.setEmail(rs.getString("email"));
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
