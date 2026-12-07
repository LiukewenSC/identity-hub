package com.cu.sso.server.application;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证通用应用注册表种子可重复执行，并包含静态 SP 与 login-boot-sample 应用。
 */
class ApplicationSeedTest {

    @TempDir
    Path tempDir;

    @Test
    void seedsApplicationsIdempotently() throws Exception {
        Path database = Files.createTempFile(tempDir, "application-seed", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        JdbcClient jdbcClient = JdbcClient.create(dataSource);

        runScripts(dataSource, "db/schema.sql", "db/data.sql");
        runScripts(dataSource, "db/data.sql");

        assertThat(count(jdbcClient)).isEqualTo(4);
        assertThat(jdbcClient.sql("""
                        SELECT application_plugin_id || ':' || application_key
                        FROM application
                        WHERE is_default = 1
                        """)
                .query(String.class)
                .single()).isEqualTo("oauth2:demo_app");
        assertThat(jdbcClient.sql("""
                        SELECT application_plugin_attributes
                        FROM application
                        WHERE application_id = 'app_identity_hub_oidc'
                        """)
                .query(String.class)
                .single())
                .contains("identity-hub-oidc")
                .contains("openid");
        assertThat(jdbcClient.sql("""
                        SELECT application_plugin_id
                        FROM application
                        WHERE application_key = 'identity-hub-oidc-demo'
                        """)
                .query(String.class)
                .single()).isEqualTo("oidc");
        assertThat(jdbcClient.sql("""
                        SELECT application_plugin_id
                        FROM application
                        WHERE application_key = 'identity-hub-oauth2-demo'
                        """)
                .query(String.class)
                .single()).isEqualTo("oauth2");
    }

    private void runScripts(DriverManagerDataSource dataSource, String... locations) {
        ClassPathResource[] resources = new ClassPathResource[locations.length];
        for (int i = 0; i < locations.length; i++) {
            resources[i] = new ClassPathResource(locations[i]);
        }
        new ResourceDatabasePopulator(resources).execute(dataSource);
    }

    private int count(JdbcClient jdbcClient) {
        return jdbcClient.sql("SELECT COUNT(*) FROM application").query(Integer.class).single();
    }
}
