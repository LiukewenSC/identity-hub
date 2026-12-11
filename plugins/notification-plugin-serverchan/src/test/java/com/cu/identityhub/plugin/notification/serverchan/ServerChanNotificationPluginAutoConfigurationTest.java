package com.cu.identityhub.plugin.notification.serverchan;

import com.cu.identityhub.plugin.notification.core.NotificationPlugin;
import com.cu.identityhub.plugin.notification.core.host.NotificationPluginBootstrap;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import javax.sql.DataSource;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * 验证自动装配能创建 ServerChan 通知插件并暴露为 NotificationPlugin Bean。
 *
 * @author kewen
 * @since 2026-12-09
 */
class ServerChanNotificationPluginAutoConfigurationTest {

    @Test
    void createsServerChanNotificationPlugin() {
        ApplicationContextRunner contextRunner = new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        ServerChanNotificationPluginAutoConfiguration.class))
                .withBean(NotificationPluginBootstrap.class,
                        () -> new NotificationPluginBootstrap(mock(DataSource.class), Map.of()));

        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(ServerChanSender.class);
            assertThat(context).hasSingleBean(ServerChanNotificationPlugin.class);
            NotificationPlugin plugin = context.getBean(ServerChanNotificationPlugin.class);
            assertThat(plugin.notificationPluginId()).isEqualTo("system_notify_serverchan");
            assertThat(plugin.displayName()).isEqualTo("ServerChan");
        });
    }
}
