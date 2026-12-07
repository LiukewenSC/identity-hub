package com.cu.sso.plugin.email;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证挑战仓储的覆盖写入、一次性消费、过期拒绝与尝试次数上限。
 *
 * @author kewen
 * @since 2026-12-07
 */
class JdbcEmailCodeChallengeRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void savesFindsAndReplacesChallenge() throws Exception {
        JdbcEmailCodeChallengeRepository repository = repository();
        long now = Instant.now().getEpochSecond();
        EmailCodeChallenge challenge = challenge("trace-1", "user@example.com", "salt-1", "hash-1", now + 300);
        challenge.setAttempts(2);
        challenge.setConsumedAt(now - 1);

        repository.saveOrReplace(challenge);

        EmailCodeChallenge saved = repository.findByTraceId("trace-1").orElseThrow();
        assertThat(saved.getEmail()).isEqualTo("user@example.com");
        assertThat(saved.getCodeHash()).isEqualTo("hash-1");

        EmailCodeChallenge replacement = challenge("trace-1", "other@example.com", "salt-2", "hash-2", now + 600);
        repository.saveOrReplace(replacement);

        EmailCodeChallenge replaced = repository.findByTraceId("trace-1").orElseThrow();
        assertThat(replaced.getEmail()).isEqualTo("other@example.com");
        assertThat(replaced.getCodeHash()).isEqualTo("hash-2");
        assertThat(replaced.getAttempts()).isZero();
        assertThat(replaced.getConsumedAt()).isNull();
    }

    @Test
    void consumesOnceAndRejectsExpiredChallenge() throws Exception {
        JdbcEmailCodeChallengeRepository repository = repository();
        long now = Instant.now().getEpochSecond();

        repository.saveOrReplace(challenge("trace-1", "user@example.com", "salt", "hash", now + 300));
        assertThat(repository.consume("trace-1", now)).isEqualTo(1);
        assertThat(repository.consume("trace-1", now)).isZero();

        repository.saveOrReplace(challenge("trace-expired", "user@example.com", "salt", "hash", now - 1));
        assertThat(repository.consume("trace-expired", now)).isZero();
    }

    @Test
    void incrementsAttemptsAndExpiresAtLimit() throws Exception {
        JdbcEmailCodeChallengeRepository repository = repository();
        long now = Instant.now().getEpochSecond();

        repository.saveOrReplace(challenge("trace-1", "user@example.com", "salt", "hash", now + 300));

        assertThat(repository.incrementAttempts("trace-1", 2, now)).isEqualTo(1);
        assertThat(repository.findByTraceId("trace-1").orElseThrow().getAttempts()).isEqualTo(1);
        assertThat(repository.incrementAttempts("trace-1", 2, now)).isEqualTo(1);

        EmailCodeChallenge limited = repository.findByTraceId("trace-1").orElseThrow();
        assertThat(limited.getAttempts()).isEqualTo(2);
        assertThat(limited.getConsumedAt()).isNotNull();
        assertThat(repository.consume("trace-1", now)).isZero();
    }

    private JdbcEmailCodeChallengeRepository repository() throws Exception {
        Path database = Files.createTempFile(tempDir, "email-code-challenge", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        JdbcClient jdbcClient = JdbcClient.create(dataSource);
        // 宿主 schema 不在插件测试类路径上，这里只复现外键父表。
        jdbcClient.sql("CREATE TABLE auth_trace (trace_id TEXT PRIMARY KEY)").update();
        JdbcEmailCodeChallengeRepository repository = new JdbcEmailCodeChallengeRepository(dataSource);
        repository.initializeSchema();
        jdbcClient.sql("INSERT INTO auth_trace (trace_id) VALUES ('trace-1')").update();
        jdbcClient.sql("INSERT INTO auth_trace (trace_id) VALUES ('trace-expired')").update();
        return repository;
    }

    private EmailCodeChallenge challenge(String traceId, String email, String salt, String hash, long expiresAt) {
        long now = Instant.now().getEpochSecond();
        EmailCodeChallenge challenge = new EmailCodeChallenge();
        challenge.setTraceId(traceId);
        challenge.setEmail(email);
        challenge.setCodeSalt(salt);
        challenge.setCodeHash(hash);
        challenge.setAttempts(0);
        challenge.setCreatedAt(now);
        challenge.setExpiresAt(expiresAt);
        challenge.setLastSentAt(now);
        return challenge;
    }
}
