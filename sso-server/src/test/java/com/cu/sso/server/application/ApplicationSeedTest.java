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
 * 验证应用插件实例种子可重复执行，包含静态 SP 与 identity-hub OIDC 示例，
 * 并确认旧 application / oauth_application 表不再创建。
 */
class ApplicationSeedTest {

    @TempDir
    Path tempDir;

    @Test
    void seedsApplicationPluginInstancesIdempotently() throws Exception {
        Path database = Files.createTempFile(tempDir, "application-plugin-instance-seed", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        JdbcClient jdbcClient = JdbcClient.create(dataSource);

        runScripts(dataSource, "db/schema.sql", "db/data.sql");
        runScripts(dataSource, "db/data.sql");

        assertThat(count(jdbcClient)).isEqualTo(5);
        assertThat(jdbcClient.sql("""
                        SELECT application_plugin_id || ':' || application_plugin_instance_key
                        FROM application_plugin_instance
                        WHERE is_default = 1
                        """)
                .query(String.class)
                .single()).isEqualTo("oauth2:demo_app");

        assertThat(jdbcClient.sql("""
                        SELECT application_plugin_attributes
                        FROM application_plugin_instance
                        WHERE application_plugin_instance_id = 'identity-hub-oidc-demo'
                        """)
                .query(String.class)
                .single())
                .contains("identity-hub-oidc-secret")
                .contains("openid");

        assertThat(jdbcClient.sql("""
                        SELECT application_plugin_id
                        FROM application_plugin_instance
                        WHERE application_plugin_instance_key = 'identity-hub-oidc-demo'
                        """)
                .query(String.class)
                .single()).isEqualTo("oidc");
        assertThat(jdbcClient.sql("""
                        SELECT application_plugin_id
                        FROM application_plugin_instance
                        WHERE application_plugin_instance_key = 'identity-hub-oauth2-demo'
                        """)
                .query(String.class)
                .single()).isEqualTo("oauth2");

        assertThat(jdbcClient.sql("""
                        SELECT application_plugin_instance_key
                        FROM application_plugin_instance
                        WHERE application_plugin_instance_id = 'identity-hub-saml-demo'
                        """)
                .query(String.class)
                .single()).isEqualTo("identity-hub-saml-sp");
        assertThat(jdbcClient.sql("""
                        SELECT application_plugin_attributes
                        FROM application_plugin_instance
                        WHERE application_plugin_instance_id = 'identity-hub-saml-demo'
                        """)
                .query(String.class)
                .single())
                .contains("http://localhost:8080/login/saml2/sso/identity-hub-saml")
                .contains("nameIdAttribute");

        assertThat(jdbcClient.sql("""
                        SELECT COUNT(*) FROM sqlite_master
                        WHERE type = 'table' AND name IN ('application', 'oauth_application')
                        """)
                .query(Integer.class)
                .single()).isZero();
    }

    private void runScripts(DriverManagerDataSource dataSource, String... locations) {
        ClassPathResource[] resources = new ClassPathResource[locations.length];
        for (int i = 0; i < locations.length; i++) {
            resources[i] = new ClassPathResource(locations[i]);
        }
        new ResourceDatabasePopulator(resources).execute(dataSource);
    }

    private int count(JdbcClient jdbcClient) {
        return jdbcClient.sql("SELECT COUNT(*) FROM application_plugin_instance").query(Integer.class).single();
    }
}
