package com.cu.identityhub.kernel.application;

import com.cu.identityhub.test.support.MySqlTestSchema;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证应用插件实例种子可重复执行：仅含管理端与用户端两个系统应用，
 * 且旧 application / oauth_application 表与默认标记列不再创建。
 *
 * @author kewen
 * @since 2026-12-11
 */
class ApplicationSeedTest {

    @Test
    void seedsApplicationPluginInstancesIdempotently() {
        try (MySqlTestSchema schema = MySqlTestSchema.create()) {
            DataSource dataSource = schema.dataSource();
            JdbcClient jdbcClient = JdbcClient.create(dataSource);

            runScripts(dataSource, "relation/sql/schema.sql", "relation/sql/data.sql");
            runScripts(dataSource, "relation/sql/data.sql");

            assertThat(count(jdbcClient)).isEqualTo(2);
            assertThat(jdbcClient.sql("""
                            SELECT application_plugin_id
                            FROM application_plugin_instance
                            WHERE application_plugin_instance_id = 'identity-hub-admin'
                            """)
                    .query(String.class)
                    .single()).isEqualTo("oidc");
            assertThat(jdbcClient.sql("""
                            SELECT application_plugin_attributes
                            FROM application_plugin_instance
                            WHERE application_plugin_instance_id = 'identity-hub-admin'
                            """)
                    .query(String.class)
                    .single())
                    // clientSecret 由测试支持层渲染为确定性测试值（生产由 db-init 随机生成）。
                    .contains("test-admin-client-secret")
                    .contains("/frontend/admin/#/oidc/callback")
                    .contains("openid");
            assertThat(jdbcClient.sql("""
                            SELECT application_plugin_attributes
                            FROM application_plugin_instance
                            WHERE application_plugin_instance_id = 'identity-hub-portal'
                            """)
                    .query(String.class)
                    .single())
                    .contains("test-portal-client-secret")
                    .contains("/frontend/portal/#/oidc/callback")
                    .contains("openid");

            assertThat(jdbcClient.sql("""
                            SELECT COUNT(*) FROM information_schema.columns
                            WHERE table_schema = DATABASE()
                              AND table_name = 'application_plugin_instance'
                              AND column_name IN ('is_default', 'default_marker')
                            """)
                    .query(Integer.class)
                    .single()).isZero();
            assertThat(jdbcClient.sql("""
                            SELECT COUNT(*) FROM information_schema.tables
                            WHERE table_schema = DATABASE()
                              AND table_name IN ('application', 'oauth_application')
                            """)
                    .query(Integer.class)
                    .single()).isZero();
        }
    }

    @Test
    void seedsSampleApplicationsOnlyWithSampleData() {
        try (MySqlTestSchema schema = MySqlTestSchema.createWithSampleData()) {
            DataSource dataSource = schema.dataSource();
            JdbcClient jdbcClient = JdbcClient.create(dataSource);

            runScripts(dataSource, "relation/sql/data.sql", "sample/sample-data.sql");

            assertThat(jdbcClient.sql("SELECT COUNT(*) FROM application_plugin_instance")
                    .query(Integer.class).single()).isEqualTo(5);
            assertThat(jdbcClient.sql("""
                            SELECT application_plugin_instance_id
                            FROM application_plugin_instance
                            WHERE id >= 100001
                            ORDER BY id
                            """)
                    .query(String.class).list())
                    .containsExactly("identity-hub-oidc-demo", "identity-hub-oauth2-demo",
                            "identity-hub-saml-demo");
            // 含内置 RBAC 种子的四条管理端准入行（hr/audit/plugin/permission-admin）。
            assertThat(jdbcClient.sql("SELECT COUNT(*) FROM application_access_grant")
                    .query(Integer.class).single()).isEqualTo(11);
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
