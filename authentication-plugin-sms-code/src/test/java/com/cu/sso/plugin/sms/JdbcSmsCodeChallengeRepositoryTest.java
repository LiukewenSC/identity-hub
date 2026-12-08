package com.cu.sso.plugin.sms;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证挑战仓储的覆盖写入、一次性消费、过期拒绝、尝试次数上限，
 * 以及手机号/实例维度的发送次数统计。
 *
 * @author kewen
 * @since 2026-12-07
 */
class JdbcSmsCodeChallengeRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void savesFindsAndReplacesChallenge() throws Exception {
        JdbcSmsCodeChallengeRepository repository = repository();
        long now = Instant.now().getEpochSecond();
        SmsCodeChallenge challenge = challenge("trace-1", "sms-code", "13900000003", "salt-1", "hash-1", now + 300);
        challenge.setAttempts(2);
        challenge.setConsumedAt(now - 1);

        repository.saveOrReplace(challenge);

        SmsCodeChallenge saved = repository.findByTraceId("trace-1").orElseThrow();
        assertThat(saved.getAuthenticationPluginInstanceId()).isEqualTo("sms-code");
        assertThat(saved.getPhone()).isEqualTo("13900000003");
        assertThat(saved.getCodeHash()).isEqualTo("hash-1");

        SmsCodeChallenge replacement = challenge("trace-1", "sms-code", "13900000003", "salt-2", "hash-2", now + 600);
        repository.saveOrReplace(replacement);

        SmsCodeChallenge replaced = repository.findByTraceId("trace-1").orElseThrow();
        assertThat(replaced.getPhone()).isEqualTo("13900000003");
        assertThat(replaced.getCodeHash()).isEqualTo("hash-2");
        assertThat(replaced.getAttempts()).isZero();
        assertThat(replaced.getConsumedAt()).isNull();
    }

    @Test
    void consumesOnceAndRejectsExpiredChallenge() throws Exception {
        JdbcSmsCodeChallengeRepository repository = repository();
        long now = Instant.now().getEpochSecond();

        repository.saveOrReplace(challenge("trace-1", "sms-code", "13900000003", "salt", "hash", now + 300));
        assertThat(repository.consume("trace-1", now)).isEqualTo(1);
        assertThat(repository.consume("trace-1", now)).isZero();

        repository.saveOrReplace(challenge("trace-expired", "sms-code", "13900000003", "salt", "hash", now - 1));
        assertThat(repository.consume("trace-expired", now)).isZero();
    }

    @Test
    void incrementsAttemptsAndExpiresAtLimit() throws Exception {
        JdbcSmsCodeChallengeRepository repository = repository();
        long now = Instant.now().getEpochSecond();

        repository.saveOrReplace(challenge("trace-1", "sms-code", "13900000003", "salt", "hash", now + 300));

        assertThat(repository.incrementAttempts("trace-1", 2, now)).isEqualTo(1);
        assertThat(repository.findByTraceId("trace-1").orElseThrow().getAttempts()).isEqualTo(1);
        assertThat(repository.incrementAttempts("trace-1", 2, now)).isEqualTo(1);

        SmsCodeChallenge limited = repository.findByTraceId("trace-1").orElseThrow();
        assertThat(limited.getAttempts()).isEqualTo(2);
        assertThat(limited.getConsumedAt()).isNotNull();
        assertThat(repository.consume("trace-1", now)).isZero();
    }

    @Test
    void countsSendsByPhoneAndInstance() throws Exception {
        JdbcSmsCodeChallengeRepository repository = repository();
        long now = Instant.now().getEpochSecond();

        repository.saveOrReplace(challenge("trace-1", "sms-code", "13900000003", "salt", "hash", now + 300));
        repository.saveOrReplace(challenge("trace-2", "sms-code", "13900000003", "salt", "hash", now + 400));
        SmsCodeChallenge replacement = challenge("trace-1", "sms-code", "13900000003", "salt-2", "hash-2", now + 600);
        replacement.setLastSentAt(now + 20);
        repository.saveOrReplace(replacement);
        repository.saveOrReplace(challenge("trace-3", "sms-other", "13900000003", "salt", "hash", now + 500));

        assertThat(repository.countByPhoneSince("sms-code", "13900000003", 0)).isEqualTo(3);
        assertThat(repository.countSince("sms-code", 0)).isEqualTo(3);
        assertThat(repository.countByPhoneSince("sms-other", "13900000003", 0)).isEqualTo(1);
        assertThat(repository.countSince("sms-other", 0)).isEqualTo(1);
        assertThat(repository.latestSentAtByPhone("13900000003")).isEqualTo(now + 20);
        assertThat(repository.latestSentAtByPhone("13900000004")).isZero();
    }

    @Test
    void deletesChallengeByTraceId() throws Exception {
        JdbcSmsCodeChallengeRepository repository = repository();
        long now = Instant.now().getEpochSecond();
        repository.saveOrReplace(challenge("trace-1", "sms-code", "13900000003", "salt", "hash", now + 300));

        repository.deleteByTraceId("trace-1");

        assertThat(repository.findByTraceId("trace-1")).isEmpty();
        assertThat(repository.countSince("sms-code", 0)).isZero();
    }

    private JdbcSmsCodeChallengeRepository repository() throws Exception {
        Path database = Files.createTempFile(tempDir, "sms-code-challenge", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        JdbcClient jdbcClient = JdbcClient.create(dataSource);
        // 宿主 schema 不在插件测试类路径上，这里只复现外键父表。
        jdbcClient.sql("CREATE TABLE auth_trace (trace_id TEXT PRIMARY KEY)").update();
        JdbcSmsCodeChallengeRepository repository = new JdbcSmsCodeChallengeRepository(dataSource);
        repository.initializeSchema();
        jdbcClient.sql("INSERT INTO auth_trace (trace_id) VALUES ('trace-1')").update();
        jdbcClient.sql("INSERT INTO auth_trace (trace_id) VALUES ('trace-2')").update();
        jdbcClient.sql("INSERT INTO auth_trace (trace_id) VALUES ('trace-3')").update();
        jdbcClient.sql("INSERT INTO auth_trace (trace_id) VALUES ('trace-expired')").update();
        return repository;
    }

    private SmsCodeChallenge challenge(String traceId, String instanceId, String phone,
                                       String salt, String hash, long expiresAt) {
        long now = Instant.now().getEpochSecond();
        SmsCodeChallenge challenge = new SmsCodeChallenge();
        challenge.setTraceId(traceId);
        challenge.setAuthenticationPluginInstanceId(instanceId);
        challenge.setPhone(phone);
        challenge.setCodeSalt(salt);
        challenge.setCodeHash(hash);
        challenge.setAttempts(0);
        challenge.setCreatedAt(now);
        challenge.setExpiresAt(expiresAt);
        challenge.setLastSentAt(now);
        return challenge;
    }
}
