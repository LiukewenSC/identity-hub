package com.cu.sso.server.application;

import com.cu.sso.application.core.model.ApplicationPluginInstanceView;
import com.cu.sso.server.repository.impl.JdbcApplicationPluginInstanceRepository;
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
 * 验证通用应用实例注册表按实例标识、插件标识 + 实例键、默认应用查询，
 * 并过滤停用实例与跨插件同键。
 */
class JdbcApplicationRegistryTest {

    @TempDir
    Path tempDir;

    @Test
    void findsApplicationByIdAndPluginKey() throws Exception {
        JdbcApplicationRegistry registry = registry();

        ApplicationPluginInstanceView demo = registry.findByApplicationPluginInstanceId("demo-app").orElseThrow();
        assertThat(demo.getApplicationPluginId()).isEqualTo("oauth2");
        assertThat(demo.getApplicationPluginInstanceKey()).isEqualTo("demo_app");
        assertThat(demo.getAttributes()).contains("demo_secret");

        assertThat(registry.findByApplicationPluginIdAndKey("oauth2", "demo_app")).isPresent();
        assertThat(registry.findByApplicationPluginIdAndKey("oidc", "identity-hub-oidc-demo")).isPresent();
        assertThat(registry.findByApplicationPluginIdAndKey("oidc", "missing")).isEmpty();
    }

    @Test
    void filtersDisabledApplicationsEverywhere() throws Exception {
        JdbcClient jdbcClient = jdbcClient();
        JdbcApplicationRegistry registry = new JdbcApplicationRegistry(
                new JdbcApplicationPluginInstanceRepository(jdbcClient));

        jdbcClient.sql("""
                        UPDATE application_plugin_instance
                        SET enabled = 0
                        WHERE application_plugin_instance_id = 'demo-app'
                        """).update();

        assertThat(registry.findByApplicationPluginInstanceId("demo-app")).isEmpty();
        assertThat(registry.findByApplicationPluginIdAndKey("oauth2", "demo_app")).isEmpty();
        assertThat(registry.findDefault()).isEmpty();
    }

    @Test
    void findsDefaultApplication() throws Exception {
        JdbcApplicationRegistry registry = registry();

        ApplicationPluginInstanceView defaultApp = registry.findDefault().orElseThrow();

        assertThat(defaultApp.getApplicationPluginInstanceId()).isEqualTo("demo-app");
        assertThat(defaultApp.getApplicationPluginInstanceKey()).isEqualTo("demo_app");
    }

    @Test
    void returnsEmptyForBlankInputs() throws Exception {
        JdbcApplicationRegistry registry = registry();

        assertThat(registry.findByApplicationPluginInstanceId(null)).isEmpty();
        assertThat(registry.findByApplicationPluginInstanceId(" ")).isEmpty();
        assertThat(registry.findByApplicationPluginIdAndKey(null, "demo_app")).isEmpty();
        assertThat(registry.findByApplicationPluginIdAndKey("oauth2", null)).isEmpty();
    }

    private JdbcApplicationRegistry registry() throws Exception {
        return new JdbcApplicationRegistry(new JdbcApplicationPluginInstanceRepository(jdbcClient()));
    }

    private JdbcClient jdbcClient() throws Exception {
        Path database = Files.createTempFile(tempDir, "application-registry", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        new ResourceDatabasePopulator(
                new ClassPathResource("db/schema.sql"),
                new ClassPathResource("db/data.sql")).execute(dataSource);
        return JdbcClient.create(dataSource);
    }
}
