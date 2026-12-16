package com.cu.identityhub.host.notification.internal.repository;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.test.support.MybatisTestSupport;
import com.cu.identityhub.host.notification.internal.repository.mybatis.mapper.NotificationSettingMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证用户默认插件、系统默认插件和系统收件人的写入、切换与清空。
 *
 * @author kewen
 * @since 2026-12-07
 */
class MybatisNotificationSettingRepositoryTest {

    private static final SnowflakeIdGenerator ID_GENERATOR = new SnowflakeIdGenerator(1, 1);
    private static final IdentifierGenerator IDENTIFIER_GENERATOR = entity -> ID_GENERATOR.nextId();

    @TempDir
    Path tempDir;

    @Test
    void savesReadsSwitchesAndClearsUserDefaultPlugin() {
        MybatisNotificationSettingRepository repository = repository();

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
        MybatisNotificationSettingRepository repository = repository();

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
        MybatisNotificationSettingRepository repository = repository();

        repository.saveDefaultUserNotificationPluginId("system_notify_sms");
        repository.saveDefaultSystemNotificationPluginId("system_notify_email");
        repository.saveDefaultSystemNotificationRecipient("admin@example.com");

        repository.clearSystemNotificationDefault();

        assertThat(repository.findDefaultUserNotificationPluginId())
                .contains("system_notify_sms");
        assertThat(repository.findDefaultSystemNotificationPluginId()).isEmpty();
        assertThat(repository.findDefaultSystemNotificationRecipient()).isEmpty();
    }

    private MybatisNotificationSettingRepository repository() {
        try {
            Path database = Files.createTempFile(tempDir, "notification-setting", ".db");
            MybatisTestSupport.Context context = MybatisTestSupport.mysql(NotificationSettingMapper.class);
            return new MybatisNotificationSettingRepository(
                    context.mapper(NotificationSettingMapper.class), IDENTIFIER_GENERATOR);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
