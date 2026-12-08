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
 * 验证用户默认插件、系统默认插件和系统收件人的写入、切换与清空。
 *
 * @author kewen
 * @since 2026-12-07
 */
class JdbcNotificationSettingRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void savesReadsSwitchesAndClearsUserDefaultPlugin() {
        JdbcNotificationSettingRepository repository = repository();

        assertThat(repository.findDefaultUserNotificationPluginId()).isEmpty();

        repository.saveDefaultUserNotificationPluginId("system_notify_email");
        assertThat(repository.findDefaultUserNotificationPluginId())
                .contains("system_notify_email");

        repository.saveDefaultUserNotificationPluginId("system_notify_sms");
        assertThat(repository.findDefaultUserNotificationPluginId())
                .contains("system_notify_sms");

        repository.clearDefaultUserNotificationPluginId();
        assertThat(repository.findDefaultUserNotificationPluginId()).isEmpty();
    }

    @Test
    void savesReadsAndClearsSystemDefaultPluginAndRecipient() {
        JdbcNotificationSettingRepository repository = repository();

        repository.saveDefaultSystemNotificationPluginId("system_notify_email");
        repository.saveDefaultSystemNotificationRecipient("admin@example.com");

        assertThat(repository.findDefaultSystemNotificationPluginId())
                .contains("system_notify_email");
        assertThat(repository.findDefaultSystemNotificationRecipient())
                .contains("admin@example.com");

        repository.clearDefaultSystemNotificationRecipient();
        assertThat(repository.findDefaultSystemNotificationRecipient()).isEmpty();
        assertThat(repository.findDefaultSystemNotificationPluginId())
                .contains("system_notify_email");

        repository.clearSystemNotificationDefault();
        assertThat(repository.findDefaultSystemNotificationPluginId()).isEmpty();
        assertThat(repository.findDefaultSystemNotificationRecipient()).isEmpty();
    }

    @Test
    void keepsUserAndSystemDefaultsIndependent() {
        JdbcNotificationSettingRepository repository = repository();

        repository.saveDefaultUserNotificationPluginId("system_notify_sms");
        repository.saveDefaultSystemNotificationPluginId("system_notify_email");
        repository.saveDefaultSystemNotificationRecipient("admin@example.com");

        repository.clearSystemNotificationDefault();

        assertThat(repository.findDefaultUserNotificationPluginId())
                .contains("system_notify_sms");
        assertThat(repository.findDefaultSystemNotificationPluginId()).isEmpty();
        assertThat(repository.findDefaultSystemNotificationRecipient()).isEmpty();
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
