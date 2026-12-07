package com.cu.sso.plugin.email;

import com.cu.sso.plugin.core.host.PluginBootstrap;
import com.cu.sso.user.directory.UserDirectory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * 验证自动装配能创建邮箱插件并完成私有表初始化。
 *
 * @author kewen
 * @since 2026-12-07
 */
class EmailCodePluginAutoConfigurationTest {

    @TempDir
    Path tempDir;

    @Test
    void createsPluginAndInitializesPrivateTable() throws Exception {
        Path database = Files.createTempFile(tempDir, "email-code-auto-config", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        JdbcClient jdbcClient = JdbcClient.create(dataSource);
        jdbcClient.sql("CREATE TABLE auth_trace (trace_id TEXT PRIMARY KEY)").update();

        ApplicationContextRunner contextRunner = new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(EmailCodePluginAutoConfiguration.class))
                .withBean(UserDirectory.class, () -> mock(UserDirectory.class))
                .withBean(PluginBootstrap.class, () -> new PluginBootstrap(dataSource, 3600, Map.of()));

        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(EmailCodePlugin.class);
            EmailCodePlugin plugin = context.getBean(EmailCodePlugin.class);
            assertThat(plugin.authenticationPluginId()).isEqualTo("system_plugin_email_code");
            assertThat(plugin.displayName()).isEqualTo("Email Login");

            Integer tableCount = jdbcClient.sql("""
                    SELECT COUNT(*) FROM sqlite_master
                    WHERE type = 'table' AND name = 'email_code_challenge'
                    """).query(Integer.class).single();
            assertThat(tableCount).isEqualTo(1);
        });
    }
}
