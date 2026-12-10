package com.cu.sso.notification.runtime.config;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.cu.sso.notification.core.NotificationPlugin;
import com.cu.sso.notification.core.NotificationPluginRegistry;
import com.cu.sso.notification.core.UserNotificationPlugin;
import com.cu.sso.notification.core.host.NotificationPluginBootstrap;
import com.cu.sso.notification.core.model.NotificationPluginInstanceView;
import com.cu.sso.notification.core.model.UserNotificationMessage;
import com.cu.sso.notification.runtime.repository.NotificationPluginInstanceRepository;
import com.cu.sso.notification.runtime.service.NotificationInstanceResolver;
import com.cu.sso.test.support.MySqlTestSchema;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证通知运行时自动装配：实例仓储、resolver、插件注册表和 bootstrap 同时可用。
 *
 * @author kewen
 * @since 2026-12-10
 */
class NotificationRuntimeAutoConfigurationTest {

    @Test
    void assemblesResolverRegistryAndBootstrap() {
        try (MySqlTestSchema schema = MySqlTestSchema.createSchemaOnly()) {
            new ApplicationContextRunner()
                    .withConfiguration(AutoConfigurations.of(
                            MybatisPlusAutoConfiguration.class,
                            NotificationRuntimeAutoConfiguration.class))
                    .withBean(DataSource.class, schema::dataSource)
                    .withBean(NotificationPlugin.class, FakeUserPlugin::new)
                    .run(context -> {
                        assertThat(context).hasSingleBean(NotificationPluginInstanceRepository.class);
                        assertThat(context).hasSingleBean(NotificationInstanceResolver.class);
                        assertThat(context).hasSingleBean(NotificationPluginRegistry.class);
                        assertThat(context).hasSingleBean(NotificationPluginBootstrap.class);
                        assertThat(context.getBean(NotificationPluginRegistry.class)
                                .findByNotificationPluginId("system_notify_email")).isPresent();
                    });
        }
    }

    private static final class FakeUserPlugin implements UserNotificationPlugin {

        @Override
        public String notificationPluginId() {
            return "system_notify_email";
        }

        @Override
        public String displayName() {
            return "Email";
        }

        @Override
        public void send(NotificationPluginInstanceView instance, UserNotificationMessage message) {
        }
    }
}
