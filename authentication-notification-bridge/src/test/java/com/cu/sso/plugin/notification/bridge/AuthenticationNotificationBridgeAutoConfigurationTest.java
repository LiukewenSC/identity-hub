package com.cu.sso.plugin.notification.bridge;

import com.cu.sso.notification.core.DefaultNotificationPluginRegistry;
import com.cu.sso.notification.core.NotificationPluginRegistry;
import com.cu.sso.notification.core.UserNotificationPlugin;
import com.cu.sso.notification.core.model.NotificationPluginInstanceView;
import com.cu.sso.notification.core.model.UserNotificationMessage;
import com.cu.sso.notification.runtime.service.NotificationInstanceResolver;
import com.cu.sso.plugin.email.EmailCodeNotificationSender;
import com.cu.sso.plugin.sms.SmsCodeNotificationSender;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证统一桥接自动装配：运行时 resolver/registry 都存在时注册一个同时服务邮件和短信的 Bean。
 *
 * @author kewen
 * @since 2026-12-10
 */
class AuthenticationNotificationBridgeAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    AuthenticationNotificationBridgeAutoConfiguration.class));

    @Test
    void createsOneBridgeForBothAuthPorts() {
        contextRunner
                .withBean(NotificationInstanceResolver.class, () -> pluginId -> Optional.empty())
                .withBean(NotificationPluginRegistry.class,
                        () -> new DefaultNotificationPluginRegistry(List.of(new FakeUserPlugin())))
                .run(context -> {
                    assertThat(context).hasSingleBean(AuthenticationNotificationBridge.class);
                    assertThat(context.getBean(EmailCodeNotificationSender.class))
                            .isSameAs(context.getBean(SmsCodeNotificationSender.class));
                });
    }

    @Test
    void skipsBridgeWhenRuntimeBeansMissing() {
        contextRunner.run(context -> assertThat(context)
                .doesNotHaveBean(AuthenticationNotificationBridge.class));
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
