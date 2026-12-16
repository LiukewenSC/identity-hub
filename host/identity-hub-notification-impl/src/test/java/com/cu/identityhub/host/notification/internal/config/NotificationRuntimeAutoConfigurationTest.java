package com.cu.identityhub.host.notification.internal.config;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.plugin.notification.core.NotificationPlugin;
import com.cu.identityhub.plugin.notification.core.NotificationPluginRegistry;
import com.cu.identityhub.plugin.notification.core.UserNotificationPlugin;
import com.cu.identityhub.plugin.notification.core.host.NotificationPluginBootstrap;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginInstanceView;
import com.cu.identityhub.plugin.notification.core.model.UserNotificationMessage;
import com.cu.identityhub.host.notification.internal.repository.NotificationPluginInstanceRepository;
import com.cu.identityhub.host.notification.service.NotificationInstanceResolver;
import com.cu.identityhub.host.notification.internal.NotificationAutoConfiguration;
import com.cu.identityhub.test.support.MySqlTestSchema;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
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

    private static final SnowflakeIdGenerator ID_GENERATOR = new SnowflakeIdGenerator(1, 1);

    @Test
    void assemblesResolverRegistryAndBootstrap() {
        try (MySqlTestSchema schema = MySqlTestSchema.createSchemaOnly()) {
            new ApplicationContextRunner()
                    .withConfiguration(AutoConfigurations.of(
                            MybatisPlusAutoConfiguration.class,
                            NotificationRuntimeAutoConfiguration.class,
                            NotificationAutoConfiguration.class))
                    .withBean(DataSource.class, schema::dataSource)
                    .withBean(IdentifierGenerator.class, () -> entity -> ID_GENERATOR.nextId())
                    .withBean(PlatformTransactionManager.class,
                            () -> new DataSourceTransactionManager(schema.dataSource()))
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
