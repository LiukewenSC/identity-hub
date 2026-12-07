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
 * 验证通知默认插件设置的写入、切换与清空。
 *
 * @author kewen
 * @since 2026-12-07
 */
class JdbcNotificationSettingRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void savesReadsSwitchesAndClearsDefaultPlugin() {
        JdbcNotificationSettingRepository repository = repository();

        assertThat(repository.findDefaultNotificationPluginId()).isEmpty();

        repository.saveDefaultNotificationPluginId("system_notify_email");
        assertThat(repository.findDefaultNotificationPluginId())
                .contains("system_notify_email");

        repository.saveDefaultNotificationPluginId("system_notify_sms");
        assertThat(repository.findDefaultNotificationPluginId())
                .contains("system_notify_sms");

        repository.clearDefaultNotificationPluginId();
        assertThat(repository.findDefaultNotificationPluginId()).isEmpty();
    }

    private JdbcNotificationSettingRepository repository() {
        try {
            Path database = Files.createTempFile(tempDir, "notification-setting", ".db");
            DriverManagerDataSource dataSource = new DriverManagerDataSource(
                    "jdbc:sqlite:" + database.toAbsolutePath());
            new ResourceDatabasePopulator(new ClassPathResource("db/schema.sql")).execute(dataSource);
            return new JdbcNotificationSettingRepository(JdbcClient.create(dataSource));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
