package com.cu.identityhub.plugin.notification.sms;

import com.cu.identityhub.plugin.notification.core.host.NotificationPluginBootstrap;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import javax.sql.DataSource;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * 验证自动装配能创建短信通知插件和 mock provider。
 *
 * @author kewen
 * @since 2026-12-07
 */
class SmsNotificationPluginAutoConfigurationTest {

    @Test
    void createsSmsNotificationPluginWithMockProvider() {
        ApplicationContextRunner contextRunner = new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SmsNotificationPluginAutoConfiguration.class))
                .withBean(NotificationPluginBootstrap.class,
                        () -> new NotificationPluginBootstrap(mock(DataSource.class), Map.of()));

        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(SmsNotificationPlugin.class);
            assertThat(context).hasSingleBean(SmsProviderSender.class);
            SmsNotificationPlugin plugin = context.getBean(SmsNotificationPlugin.class);
            assertThat(plugin.notificationPluginId()).isEqualTo("system_notify_sms");
            assertThat(plugin.displayName()).isEqualTo("SMS");
            assertThat(context.getBean(SmsProviderSender.class).provider()).isEqualTo("mock");
        });
    }
}
