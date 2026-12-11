package com.cu.identityhub.plugin.notification.email;

import com.cu.identityhub.plugin.notification.core.host.NotificationPluginBootstrap;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import javax.sql.DataSource;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * 验证自动装配能创建邮件通知插件并暴露为 NotificationPlugin Bean。
 *
 * @author kewen
 * @since 2026-12-07
 */
class EmailNotificationPluginAutoConfigurationTest {

    @Test
    void createsEmailNotificationPlugin() {
        ApplicationContextRunner contextRunner = new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(EmailNotificationPluginAutoConfiguration.class))
                .withBean(NotificationPluginBootstrap.class,
                        () -> new NotificationPluginBootstrap(mock(DataSource.class), Map.of()));

        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(EmailNotificationPlugin.class);
            EmailNotificationPlugin plugin = context.getBean(EmailNotificationPlugin.class);
            assertThat(plugin.notificationPluginId()).isEqualTo("system_notify_email");
            assertThat(plugin.displayName()).isEqualTo("Email");
        });
    }
}
