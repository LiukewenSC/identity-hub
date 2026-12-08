package com.cu.sso.user.directory.internal;

import com.cu.sso.user.directory.PasswordCredentialManager;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;

/**
 * 密码凭据写入的 Jdbc 实现：使用 SQLite UPSERT 保证单条语句原子写入。
 *
 * @author kewen
 * @since 2026-12-08
 */
public final class JdbcPasswordCredentialManager implements PasswordCredentialManager {

    private static final String UPSERT_PASSWORD = """
            INSERT INTO ud_user_credential
              (user_id, password, enabled, create_time, update_time)
            VALUES
              (:userId, :password, 1, :createTime, :updateTime)
            ON CONFLICT(user_id) DO UPDATE SET
              password = excluded.password,
              update_time = excluded.update_time
            """;

    private static final String UPSERT_ENABLED = """
            INSERT INTO ud_user_credential
              (user_id, password, enabled, create_time, update_time)
            VALUES
              (:userId, NULL, :enabled, :createTime, :updateTime)
            ON CONFLICT(user_id) DO UPDATE SET
              enabled = excluded.enabled,
              update_time = excluded.update_time
            """;

    private final JdbcClient jdbcClient;

    private final PasswordEncoder passwordEncoder;

    public JdbcPasswordCredentialManager(JdbcClient jdbcClient, PasswordEncoder passwordEncoder) {
        this.jdbcClient = jdbcClient;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void setPassword(long userId, String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalArgumentException("password must not be blank");
        }
        requireUser(userId);
        long now = Instant.now().getEpochSecond();
        jdbcClient.sql(UPSERT_PASSWORD)
                .param("userId", userId)
                .param("password", passwordEncoder.encode(rawPassword))
                .param("createTime", now)
                .param("updateTime", now)
                .update();
    }

    @Override
    public void setEnabled(long userId, boolean enabled) {
        requireUser(userId);
        long now = Instant.now().getEpochSecond();
        jdbcClient.sql(UPSERT_ENABLED)
                .param("userId", userId)
                .param("enabled", enabled ? 1 : 0)
                .param("createTime", now)
                .param("updateTime", now)
                .update();
    }

    /** 新表没有外键，写入凭据前必须显式确认用户存在。 */
    private void requireUser(long userId) {
        Integer count = jdbcClient.sql("SELECT COUNT(*) FROM ud_user WHERE id = :userId")
                .param("userId", userId)
                .query(Integer.class)
                .single();
        if (count == null || count == 0) {
            throw new IllegalArgumentException("user not found");
        }
    }
}
