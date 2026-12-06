package com.cu.sso.plugin.oidc;

import com.cu.sso.plugin.oidc.OidcAuthContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 OIDC 上下文仓储的保存、过期与一次性消费。
 *
 * @author kewen
 * @since 2026-12-05
 */
class JdbcOidcAuthContextRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void savesFindsAndConsumesContextOnce() throws Exception {
        JdbcOidcAuthContextRepository repository = repository();
        long now = Instant.now().getEpochSecond();
        OidcAuthContext context = context("trace-1", "state-1", now + 3600);

        repository.save(context);

        assertThat(repository.findByState("state-1")).isPresent();
        assertThat(repository.consumeByState("state-1")).isEqualTo(1);
        assertThat(repository.consumeByState("state-1")).isZero();
        assertThat(repository.findByState("state-1")).isEmpty();
    }

    @Test
    void expiredContextIsNotVisible() throws Exception {
        JdbcOidcAuthContextRepository repository = repository();
        long now = Instant.now().getEpochSecond();

        repository.save(context("trace-1", "state-expired", now - 1));

        assertThat(repository.findByState("state-expired")).isEmpty();
        assertThat(repository.consumeByState("state-expired")).isZero();
    }

    private JdbcOidcAuthContextRepository repository() throws Exception {
        Path database = Files.createTempFile(tempDir, "oidc-context", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        JdbcClient jdbcClient = JdbcClient.create(dataSource);
        // 宿主 schema 不在插件测试类路径上，这里只复现外键父表，上下文表由插件自己建。
        jdbcClient.sql("CREATE TABLE auth_trace (trace_id TEXT PRIMARY KEY)").update();
        JdbcOidcAuthContextRepository repository = new JdbcOidcAuthContextRepository(dataSource);
        repository.initializeSchema();
        jdbcClient.sql("INSERT INTO auth_trace (trace_id) VALUES ('trace-1')").update();
        return repository;
    }

    private OidcAuthContext context(String traceId, String state, long expiresAt) {
        OidcAuthContext context = new OidcAuthContext();
        context.setTraceId(traceId);
        context.setState(state);
        context.setNonce("nonce-" + state);
        context.setCodeVerifier("verifier-" + state);
        context.setCreatedAt(Instant.now().getEpochSecond());
        context.setExpiresAt(expiresAt);
        return context;
    }
}
