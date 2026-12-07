package com.cu.sso.plugin.saml;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class JdbcSamlAuthContextRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void savesFindsAndConsumesContextOnce() throws Exception {
        JdbcSamlAuthContextRepository repository = repository();
        long now = Instant.now().getEpochSecond();
        SamlAuthContext context = context("trace-1", "state-1", now + 3600);

        repository.save(context);

        assertThat(repository.findByState("state-1")).isPresent();
        assertThat(repository.consumeByState("state-1")).isEqualTo(1);
        assertThat(repository.consumeByState("state-1")).isZero();
        assertThat(repository.findByState("state-1")).isEmpty();
    }

    @Test
    void expiredContextIsNotVisible() throws Exception {
        JdbcSamlAuthContextRepository repository = repository();
        long now = Instant.now().getEpochSecond();

        repository.save(context("trace-expired", "state-expired", now - 1));

        assertThat(repository.findByState("state-expired")).isEmpty();
        assertThat(repository.consumeByState("state-expired")).isZero();
    }

    private JdbcSamlAuthContextRepository repository() throws Exception {
        Path database = Files.createTempFile(tempDir, "saml-context", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource("jdbc:sqlite:" + database.toAbsolutePath());
        JdbcClient jdbcClient = JdbcClient.create(dataSource);
        jdbcClient.sql("CREATE TABLE auth_trace (trace_id TEXT PRIMARY KEY)").update();
        JdbcSamlAuthContextRepository repository = new JdbcSamlAuthContextRepository(dataSource);
        repository.initializeSchema();
        jdbcClient.sql("INSERT INTO auth_trace (trace_id) VALUES ('trace-1')").update();
        jdbcClient.sql("INSERT INTO auth_trace (trace_id) VALUES ('trace-expired')").update();
        return repository;
    }

    private SamlAuthContext context(String traceId, String state, long expiresAt) {
        SamlAuthContext context = new SamlAuthContext();
        context.setTraceId(traceId);
        context.setState(state);
        context.setRequestId("_request-" + state);
        context.setCreatedAt(Instant.now().getEpochSecond());
        context.setExpiresAt(expiresAt);
        return context;
    }
}
