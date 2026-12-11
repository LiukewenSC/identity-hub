package com.cu.identityhub.host.notification.internal.repository;

import com.cu.identityhub.host.notification.domain.NotificationPluginInstanceBo;
import com.cu.identityhub.host.notification.internal.repository.mybatis.mapper.NotificationPluginInstanceMapper;
import com.cu.identityhub.test.support.MybatisTestSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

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
class MybatisNotificationPluginInstanceRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void createsNotificationTablesAndEnabledIndex() {
        JdbcClient jdbcClient = context().jdbcClient();

        List<String> names = jdbcClient.sql("""
                        SELECT table_name AS name FROM information_schema.tables
                        WHERE table_schema = DATABASE()
                        UNION ALL
                        SELECT index_name AS name FROM information_schema.statistics
                        WHERE table_schema = DATABASE()
                        """)
                .query(String.class)
                .list();

        assertThat(names).contains(
                "notification_plugin_instance",
                "notification_setting",
                "uk_notification_plugin_enabled");
    }

    @Test
    void listsAllInstancesIncludingDisabledInStableOrder() {
        MybatisNotificationPluginInstanceRepository repository = repository();
        repository.insert(instance("email-backup", "system_notify_email", "Email Backup", false));
        repository.insert(instance("email-primary", "system_notify_email", "Email Primary", true));

        assertThat(repository.findAllIncludingDisabled())
                .extracting(NotificationPluginInstanceBo::getNotificationPluginInstanceId)
                .containsExactly("email-backup", "email-primary");

        repository.updateEnabled("email-primary", false);

        assertThat(repository.findAllIncludingDisabled()).hasSize(2);
        assertThat(repository.findEnabledByPluginId("system_notify_email")).isEmpty();
        assertThat(repository.findByInstanceIdIncludingDisabled("email-primary")).isPresent();
    }

    @Test
    void findsEnabledInstanceByPluginId() {
        MybatisNotificationPluginInstanceRepository repository = repository();
        repository.insert(instance("email-primary", "system_notify_email", "Email Primary", true));
        repository.insert(instance("sms-mock", "system_notify_sms", "SMS Mock", true));

        assertThat(repository.findEnabledByPluginId("system_notify_email"))
                .isPresent()
                .get()
                .extracting(NotificationPluginInstanceBo::getNotificationPluginInstanceId)
                .isEqualTo("email-primary");
        assertThat(repository.findEnabledByPluginId("missing")).isEmpty();
    }

    @Test
    void enforcesAtMostOneEnabledInstancePerPlugin() {
        MybatisNotificationPluginInstanceRepository repository = repository();
        repository.insert(instance("email-primary", "system_notify_email", "Email Primary", true));

        assertThatThrownBy(() -> repository.insert(
                instance("email-backup", "system_notify_email", "Email Backup", true)))
                .isInstanceOf(DataAccessException.class);

        repository.insert(instance("sms-mock", "system_notify_sms", "SMS Mock", true));
        assertThat(repository.findEnabledByPluginId("system_notify_sms")).isPresent();
    }

    @Test
    void updatesNameAndAttributesWithoutChangingIdentityOrEnabled() {
        MybatisNotificationPluginInstanceRepository repository = repository();
        repository.insert(instance("email-primary", "system_notify_email", "Email Primary", true));
        NotificationPluginInstanceBo instance = repository
                .findByInstanceIdIncludingDisabled("email-primary")
                .orElseThrow();

        instance.setName("Renamed Email");
        instance.setNotificationPluginAttributes("{\"smtpHost\":\"smtp.example.com\"}");
        repository.update(instance);

        NotificationPluginInstanceBo updated = repository
                .findByInstanceIdIncludingDisabled("email-primary")
                .orElseThrow();
        assertThat(updated.getName()).isEqualTo("Renamed Email");
        assertThat(updated.getNotificationPluginAttributes()).contains("smtp.example.com");
        assertThat(updated.getNotificationPluginId()).isEqualTo("system_notify_email");
        assertThat(updated.isEnabled()).isTrue();
    }

    @Test
    void updatesEnabledAndHardDeletesInstance() {
        MybatisNotificationPluginInstanceRepository repository = repository();
        repository.insert(instance("sms-mock", "system_notify_sms", "SMS Mock", false));

        assertThat(repository.existsByInstanceId("sms-mock")).isTrue();
        repository.updateEnabled("sms-mock", true);
        assertThat(repository.findEnabledByPluginId("system_notify_sms")).isPresent();

        repository.deleteByInstanceId("sms-mock");
        assertThat(repository.findByInstanceIdIncludingDisabled("sms-mock")).isEmpty();
        assertThat(repository.existsByInstanceId("sms-mock")).isFalse();
    }

    private MybatisNotificationPluginInstanceRepository repository() {
        return new MybatisNotificationPluginInstanceRepository(
                context().mapper(NotificationPluginInstanceMapper.class));
    }

    private MybatisTestSupport.Context context() {
        try {
            Path database = Files.createTempFile(tempDir, "notification-plugin-instance", ".db");
            return MybatisTestSupport.mysql(NotificationPluginInstanceMapper.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private NotificationPluginInstanceBo instance(String instanceId, String pluginId,
                                                String name, boolean enabled) {
        NotificationPluginInstanceBo instance = new NotificationPluginInstanceBo();
        instance.setNotificationPluginInstanceId(instanceId);
        instance.setNotificationPluginId(pluginId);
        instance.setName(name);
        instance.setEnabled(enabled);
        instance.setNotificationPluginAttributes("{}");
        return instance;
    }
}
