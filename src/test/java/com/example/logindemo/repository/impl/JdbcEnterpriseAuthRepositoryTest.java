package com.example.logindemo.repository.impl;

import com.example.logindemo.model.EnterpriseAuth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证认证源实例仓储读写插件标识、实例 attributes 和用户映射字段。
 *
 * @author kewen
 * @since 2026-12-05
 */
class JdbcEnterpriseAuthRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void readsAuthenticationSourceInstances() throws Exception {
        JdbcEnterpriseAuthRepository repository = repository();

        EnterpriseAuth password = repository.findByEnterpriseAuthId("password").orElseThrow();
        EnterpriseAuth oidc = repository.findByEnterpriseAuthId("oidc").orElseThrow();

        assertThat(password.getAuthenticationPluginId()).isEqualTo("system_plugin_password");
        assertThat(password.getAuthPluginAttributes()).isEqualTo("{}");
        assertThat(password.getUserFieldMapping()).isEqualTo("username");
        assertThat(oidc.getAuthenticationPluginId()).isEqualTo("system_plugin_oidc");
        assertThat(oidc.getAuthPluginAttributes()).contains("instance-a-client");
        assertThat(oidc.getUserFieldMapping()).isEqualTo("username");
        assertThat(repository.findByEnterpriseAuthUuid("auth_uuid_oidc")).isPresent();
        assertThat(repository.findAll()).extracting(EnterpriseAuth::getEnterpriseAuthId)
                .containsExactly("password", "oidc");
    }

    @Test
    void updatesAuthenticationSourceAttributes() throws Exception {
        JdbcEnterpriseAuthRepository repository = repository();

        repository.updateAuthPluginAttributes("oidc", "{\"clientId\":\"instance-b-client\"}");

        assertThat(repository.findByEnterpriseAuthId("oidc").orElseThrow().getAuthPluginAttributes())
                .isEqualTo("{\"clientId\":\"instance-b-client\"}");
    }

    private JdbcEnterpriseAuthRepository repository() throws Exception {
        Path database = Files.createTempFile(tempDir, "enterprise-auth", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        new ResourceDatabasePopulator(new ClassPathResource("db/schema.sql"),
                new ClassPathResource("db/data.sql")).execute(dataSource);
        JdbcClient jdbcClient = JdbcClient.create(dataSource);
        jdbcClient.sql("UPDATE enterprise_auth SET auth_plugin_attributes = "
                        + "'{\"clientId\":\"instance-a-client\"}' WHERE enterprise_auth_id = 'oidc'")
                .update();
        return new JdbcEnterpriseAuthRepository(jdbcClient);
    }
}
