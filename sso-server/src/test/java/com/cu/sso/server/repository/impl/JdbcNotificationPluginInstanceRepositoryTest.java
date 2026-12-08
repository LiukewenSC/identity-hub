package com.cu.sso.server.repository.impl;

import com.cu.sso.server.model.NotificationPluginInstance;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证通知源仓储的启用过滤、单启用唯一约束、更新与硬删除。
 *
 * @author kewen
 * @since 2026-12-07
 */
class JdbcNotificationPluginInstanceRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void createsNotificationTablesAndEnabledIndex() {
        JdbcClient jdbcClient = jdbcClient();

        List<String> names = jdbcClient.sql("""
                        SELECT name FROM sqlite_master
                        WHERE type IN ('table', 'index')
                        """)
                .query(String.class)
                .list();

        assertThat(names).contains(
                "notification_plugin_instance",
                "notification_setting",
                "ux_notification_plugin_instance_enabled");
    }

    @Test
    void listsAllInstancesIncludingDisabledInStableOrder() {
        JdbcNotificationPluginInstanceRepository repository = repository();
        repository.insert(instance("email-backup", "system_notify_email", "Email Backup", false));
        repository.insert(instance("email-primary", "system_notify_email", "Email Primary", true));

        assertThat(repository.findAllIncludingDisabled())
                .extracting(NotificationPluginInstance::getNotificationPluginInstanceId)
                .containsExactly("email-backup", "email-primary");

        repository.updateEnabled("email-primary", false);

        assertThat(repository.findAllIncludingDisabled()).hasSize(2);
        assertThat(repository.findEnabledByPluginId("system_notify_email")).isEmpty();
        assertThat(repository.findByInstanceIdIncludingDisabled("email-primary")).isPresent();
    }

    @Test
    void findsEnabledInstanceByPluginId() {
        JdbcNotificationPluginInstanceRepository repository = repository();
        repository.insert(instance("email-primary", "system_notify_email", "Email Primary", true));
        repository.insert(instance("sms-mock", "system_notify_sms", "SMS Mock", true));

        assertThat(repository.findEnabledByPluginId("system_notify_email"))
                .isPresent()
                .get()
                .extracting(NotificationPluginInstance::getNotificationPluginInstanceId)
                .isEqualTo("email-primary");
        assertThat(repository.findEnabledByPluginId("missing")).isEmpty();
    }

    @Test
    void enforcesAtMostOneEnabledInstancePerPlugin() {
        JdbcNotificationPluginInstanceRepository repository = repository();
        repository.insert(instance("email-primary", "system_notify_email", "Email Primary", true));

        assertThatThrownBy(() -> repository.insert(
                instance("email-backup", "system_notify_email", "Email Backup", true)))
                .isInstanceOf(DataAccessException.class);

        repository.insert(instance("sms-mock", "system_notify_sms", "SMS Mock", true));
        assertThat(repository.findEnabledByPluginId("system_notify_sms")).isPresent();
    }

    @Test
    void updatesNameAndAttributesWithoutChangingIdentityOrEnabled() {
        JdbcNotificationPluginInstanceRepository repository = repository();
        repository.insert(instance("email-primary", "system_notify_email", "Email Primary", true));
        NotificationPluginInstance instance = repository
                .findByInstanceIdIncludingDisabled("email-primary")
                .orElseThrow();

        instance.setName("Renamed Email");
        instance.setNotificationPluginAttributes("{\"smtpHost\":\"smtp.example.com\"}");
        repository.update(instance);

        NotificationPluginInstance updated = repository
                .findByInstanceIdIncludingDisabled("email-primary")
                .orElseThrow();
        assertThat(updated.getName()).isEqualTo("Renamed Email");
        assertThat(updated.getNotificationPluginAttributes()).contains("smtp.example.com");
        assertThat(updated.getNotificationPluginId()).isEqualTo("system_notify_email");
        assertThat(updated.isEnabled()).isTrue();
    }

    @Test
    void updatesEnabledAndHardDeletesInstance() {
        JdbcNotificationPluginInstanceRepository repository = repository();
        repository.insert(instance("sms-mock", "system_notify_sms", "SMS Mock", false));

        assertThat(repository.existsByInstanceId("sms-mock")).isTrue();
        repository.updateEnabled("sms-mock", true);
        assertThat(repository.findEnabledByPluginId("system_notify_sms")).isPresent();

        repository.deleteByInstanceId("sms-mock");
        assertThat(repository.findByInstanceIdIncludingDisabled("sms-mock")).isEmpty();
        assertThat(repository.existsByInstanceId("sms-mock")).isFalse();
    }

    private JdbcNotificationPluginInstanceRepository repository() {
        return new JdbcNotificationPluginInstanceRepository(jdbcClient());
    }

    private NotificationPluginInstance instance(String instanceId, String pluginId,
                                                String name, boolean enabled) {
        NotificationPluginInstance instance = new NotificationPluginInstance();
        instance.setNotificationPluginInstanceUuid(UUID.randomUUID().toString());
        instance.setNotificationPluginInstanceId(instanceId);
        instance.setNotificationPluginId(pluginId);
        instance.setName(name);
        instance.setEnabled(enabled);
        instance.setNotificationPluginAttributes("{}");
        return instance;
    }

    private JdbcClient jdbcClient() {
        try {
            Path database = Files.createTempFile(tempDir, "notification-plugin-instance", ".db");
            DriverManagerDataSource dataSource = new DriverManagerDataSource(
                    "jdbc:sqlite:" + database.toAbsolutePath());
            new ResourceDatabasePopulator(new ClassPathResource("db/schema.sql")).execute(dataSource);
            return JdbcClient.create(dataSource);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
