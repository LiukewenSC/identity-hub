package com.example.logindemo.repository.impl;

import com.example.logindemo.model.OidcAuthContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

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
        new ResourceDatabasePopulator(new ClassPathResource("db/schema.sql")).execute(dataSource);
        JdbcClient jdbcClient = JdbcClient.create(dataSource);
        jdbcClient.sql("""
                INSERT INTO auth_trace
                    (trace_id, authentication_plugin_id, enterprise_auth_uuid, enterprise_auth_id,
                     login_state_id, status, created_at, expires_at)
                VALUES
                    ('trace-1', 'system_plugin_oidc', 'auth-oidc', 'oidc',
                     'login-1', 'PENDING', 1, 4102444800)
                """).update();
        return new JdbcOidcAuthContextRepository(jdbcClient);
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
