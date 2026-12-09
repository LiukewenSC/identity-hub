package com.cu.sso.server.application;

import com.cu.sso.test.support.MySqlTestSchema;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证应用插件实例种子可重复执行，包含静态 SP 与 identity-hub OIDC 示例，
 * 并确认旧 application / oauth_application 表不再创建。
 */
class ApplicationSeedTest {

    @Test
    void seedsApplicationPluginInstancesIdempotently() {
        try (MySqlTestSchema schema = MySqlTestSchema.create()) {
            DataSource dataSource = schema.dataSource();
            JdbcClient jdbcClient = JdbcClient.create(dataSource);

            runScripts(dataSource, "relation/sql/schema.sql", "relation/sql/data.sql");
            runScripts(dataSource, "relation/sql/data.sql");

            assertThat(count(jdbcClient)).isEqualTo(5);
            assertThat(jdbcClient.sql("""
                            SELECT CONCAT(application_plugin_id, ':', application_plugin_instance_key)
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
                            SELECT COUNT(*) FROM information_schema.tables
                            WHERE table_schema = DATABASE()
                              AND table_name IN ('application', 'oauth_application')
                            """)
                    .query(Integer.class)
                    .single()).isZero();
        }
    }

    private void runScripts(DataSource dataSource, String... locations) {
        ClassPathResource[] resources = new ClassPathResource[locations.length];
        for (int i = 0; i < locations.length; i++) {
            resources[i] = new ClassPathResource(locations[i]);
        }
        new ResourceDatabasePopulator(resources).execute(dataSource);
    }

    private int count(JdbcClient jdbcClient) {
        return jdbcClient.sql("SELECT COUNT(*) FROM application_plugin_instance")
                .query(Integer.class)
                .single();
    }
}
