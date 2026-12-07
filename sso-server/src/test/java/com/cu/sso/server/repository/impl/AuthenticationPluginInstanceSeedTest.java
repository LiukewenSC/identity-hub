package com.cu.sso.server.repository.impl;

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
 * 验证认证源种子只执行一次：删除种子实例后再次执行 data.sql，不会被重新插入。
 */
class AuthenticationPluginInstanceSeedTest {

    @TempDir
    Path tempDir;

    @Test
    void doesNotResurrectDeletedSeedInstance() throws Exception {
        Path database = Files.createTempFile(tempDir, "authentication-plugin-instance-seed", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        JdbcClient jdbcClient = JdbcClient.create(dataSource);

        runScripts(dataSource, "db/schema.sql", "db/data.sql");

        assertThat(countByInstanceId(jdbcClient, "password")).isEqualTo(1);
        assertThat(countByInstanceId(jdbcClient, "oidc")).isEqualTo(1);
        assertThat(countSeedMarker(jdbcClient)).isEqualTo(1);

        jdbcClient.sql("DELETE FROM authentication_plugin_instance WHERE authentication_plugin_instance_id = 'password'")
                .update();
        runScripts(dataSource, "db/data.sql");

        assertThat(countByInstanceId(jdbcClient, "password")).isZero();
        assertThat(countByInstanceId(jdbcClient, "oidc")).isEqualTo(1);
    }

    private void runScripts(DriverManagerDataSource dataSource, String... locations) {
        ClassPathResource[] resources = new ClassPathResource[locations.length];
        for (int i = 0; i < locations.length; i++) {
            resources[i] = new ClassPathResource(locations[i]);
        }
        new ResourceDatabasePopulator(resources).execute(dataSource);
    }

    private int countByInstanceId(JdbcClient jdbcClient, String instanceId) {
        return jdbcClient.sql("SELECT COUNT(*) FROM authentication_plugin_instance WHERE authentication_plugin_instance_id = :id")
                .param("id", instanceId)
                .query(Integer.class)
                .single();
    }

    private int countSeedMarker(JdbcClient jdbcClient) {
        return jdbcClient.sql("SELECT COUNT(*) FROM seed_state WHERE seed_key = 'auth-instances-v1'")
                .query(Integer.class)
                .single();
    }
}
