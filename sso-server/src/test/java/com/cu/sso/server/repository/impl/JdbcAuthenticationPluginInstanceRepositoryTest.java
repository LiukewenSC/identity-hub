package com.cu.sso.server.repository.impl;

import com.cu.sso.server.model.AuthenticationPluginInstance;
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
class JdbcAuthenticationPluginInstanceRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void readsAuthenticationPluginInstances() throws Exception {
        JdbcAuthenticationPluginInstanceRepository repository = repository();

        AuthenticationPluginInstance password = repository.findByAuthenticationPluginInstanceId("password").orElseThrow();
        AuthenticationPluginInstance oidc = repository.findByAuthenticationPluginInstanceId("oidc").orElseThrow();

        assertThat(password.getAuthenticationPluginId()).isEqualTo("system_plugin_password");
        assertThat(password.getAuthPluginAttributes()).isEqualTo("{}");
        assertThat(password.getUserFieldMapping()).isEqualTo("username");
        assertThat(oidc.getAuthenticationPluginId()).isEqualTo("system_plugin_oidc");
        assertThat(oidc.getAuthPluginAttributes()).contains("instance-a-client");
        assertThat(oidc.getUserFieldMapping()).isEqualTo("username");
        assertThat(repository.findByAuthenticationPluginInstanceUuid("auth_uuid_oidc")).isPresent();
        assertThat(repository.findAll()).extracting(AuthenticationPluginInstance::getAuthenticationPluginInstanceId)
                .containsExactly("password", "oidc", "email-code");
    }

    @Test
    void updatesAuthenticationPluginInstanceAttributes() throws Exception {
        JdbcAuthenticationPluginInstanceRepository repository = repository();

        repository.updateAuthPluginAttributes("oidc", "{\"clientId\":\"instance-b-client\"}");

        assertThat(repository.findByAuthenticationPluginInstanceId("oidc").orElseThrow().getAuthPluginAttributes())
                .isEqualTo("{\"clientId\":\"instance-b-client\"}");
    }

    private JdbcAuthenticationPluginInstanceRepository repository() throws Exception {
        Path database = Files.createTempFile(tempDir, "authentication-plugin-instance", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        new ResourceDatabasePopulator(new ClassPathResource("db/schema.sql"),
                new ClassPathResource("db/data.sql")).execute(dataSource);
        JdbcClient jdbcClient = JdbcClient.create(dataSource);
        jdbcClient.sql("UPDATE authentication_plugin_instance SET auth_plugin_attributes = "
                        + "'{\"clientId\":\"instance-a-client\"}' WHERE authentication_plugin_instance_id = 'oidc'")
                .update();
        return new JdbcAuthenticationPluginInstanceRepository(jdbcClient);
    }
}
