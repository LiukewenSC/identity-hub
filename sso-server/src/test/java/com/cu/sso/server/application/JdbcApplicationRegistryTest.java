package com.cu.sso.server.application;

import com.cu.sso.application.core.model.ApplicationInstanceView;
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
 * 验证通用应用注册表按应用标识、插件标识 + 应用键、默认应用查询，
 * 并过滤停用应用与跨插件同键。
 */
class JdbcApplicationRegistryTest {

    @TempDir
    Path tempDir;

    @Test
    void findsApplicationByIdAndPluginKey() throws Exception {
        JdbcApplicationRegistry registry = registry();

        ApplicationInstanceView demo = registry.findByApplicationId("app_demo_001").orElseThrow();
        assertThat(demo.getApplicationPluginId()).isEqualTo("oauth2");
        assertThat(demo.getApplicationKey()).isEqualTo("demo_app");
        assertThat(demo.getAttributes()).contains("demo_secret");

        assertThat(registry.findByPluginIdAndKey("oauth2", "client_50d901b5844247df")).isPresent();
        assertThat(registry.findByPluginIdAndKey("oidc", "client_50d901b5844247df")).isPresent();
        assertThat(registry.findByPluginIdAndKey("oidc", "missing")).isEmpty();
    }

    @Test
    void filtersDisabledApplicationsEverywhere() throws Exception {
        JdbcClient jdbcClient = jdbcClient();
        JdbcApplicationRegistry registry = new JdbcApplicationRegistry(jdbcClient);

        jdbcClient.sql("UPDATE application SET enabled = 0 WHERE application_id = 'app_demo_001'").update();

        assertThat(registry.findByApplicationId("app_demo_001")).isEmpty();
        assertThat(registry.findByPluginIdAndKey("oauth2", "demo_app")).isEmpty();
        assertThat(registry.findDefault()).isEmpty();
    }

    @Test
    void findsDefaultApplication() throws Exception {
        JdbcApplicationRegistry registry = registry();

        ApplicationInstanceView defaultApp = registry.findDefault().orElseThrow();

        assertThat(defaultApp.getApplicationId()).isEqualTo("app_demo_001");
        assertThat(defaultApp.getApplicationKey()).isEqualTo("demo_app");
    }

    @Test
    void returnsEmptyForBlankInputs() throws Exception {
        JdbcApplicationRegistry registry = registry();

        assertThat(registry.findByApplicationId(null)).isEmpty();
        assertThat(registry.findByApplicationId(" ")).isEmpty();
        assertThat(registry.findByPluginIdAndKey(null, "demo_app")).isEmpty();
        assertThat(registry.findByPluginIdAndKey("oauth2", null)).isEmpty();
    }

    private JdbcApplicationRegistry registry() throws Exception {
        return new JdbcApplicationRegistry(jdbcClient());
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
