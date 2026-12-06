package com.cu.sso.server.repository.impl;

import com.cu.sso.server.model.AuthTrace;
import com.cu.sso.server.model.TraceStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证认证轨迹仓储保存并读回插件实例标识。
 *
 * @author kewen
 * @since 2026-12-05
 */
class JdbcAuthTraceRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void savesAndReadsAuthenticationPluginId() throws Exception {
        JdbcAuthTraceRepository repository = repository();
        long now = Instant.now().getEpochSecond();
        AuthTrace trace = new AuthTrace();
        trace.setTraceId("trace-1");
        trace.setAuthenticationPluginId("system_plugin_oidc");
        trace.setAuthenticationPluginInstanceUuid("auth_uuid_oidc");
        trace.setAuthenticationPluginInstanceId("oidc");
        trace.setLoginStateId("login-1");
        trace.setStatus(TraceStatus.PENDING);
        trace.setAuthSuccess(false);
        trace.setCreatedAt(now);
        trace.setExpiresAt(now + 3600);

        repository.save(trace);

        assertThat(repository.findById("trace-1"))
                .get().extracting(AuthTrace::getAuthenticationPluginId)
                .isEqualTo("system_plugin_oidc");
    }

    private JdbcAuthTraceRepository repository() throws Exception {
        Path database = Files.createTempFile(tempDir, "auth-trace", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        new ResourceDatabasePopulator(new ClassPathResource("db/schema.sql")).execute(dataSource);
        return new JdbcAuthTraceRepository(JdbcClient.create(dataSource));
    }
}
