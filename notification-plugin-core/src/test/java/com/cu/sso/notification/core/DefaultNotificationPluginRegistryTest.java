package com.cu.sso.notification.core;

import com.cu.sso.notification.core.model.NotificationMessage;
import com.cu.sso.notification.core.model.NotificationPluginInstanceView;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 通知插件注册表契约测试：验证按插件标识查找、覆盖注册和全量返回。
 *
 * @author kewen
 * @since 2026-12-07
 */
class DefaultNotificationPluginRegistryTest {

    @Test
    void findsPluginByNotificationPluginId() {
        StubPlugin email = new StubPlugin("system_notify_email");
        DefaultNotificationPluginRegistry registry = new DefaultNotificationPluginRegistry(List.of(email));

        assertEquals(Optional.of(email), registry.findByNotificationPluginId("system_notify_email"));
        assertTrue(registry.findByNotificationPluginId("missing").isEmpty());
    }

    @Test
    void replacesPluginWithSameNotificationPluginId() {
        DefaultNotificationPluginRegistry registry = new DefaultNotificationPluginRegistry(List.of());
        registry.register(new StubPlugin("system_notify_sms"));
        StubPlugin replacement = new StubPlugin("system_notify_sms");
        registry.register(replacement);

        assertEquals(1, registry.getAllPlugins().size());
        assertSame(replacement, registry.findByNotificationPluginId("system_notify_sms").orElseThrow());
    }

    @Test
    void returnsAllRegisteredPlugins() {
        StubPlugin email = new StubPlugin("system_notify_email");
        StubPlugin sms = new StubPlugin("system_notify_sms");
        DefaultNotificationPluginRegistry registry = new DefaultNotificationPluginRegistry(List.of(email, sms));

        assertTrue(registry.getAllPlugins().containsAll(List.of(email, sms)));
        assertEquals(2, registry.getAllPlugins().size());
    }

    /** 注册表测试用的最小插件实现。 */
    private static final class StubPlugin implements NotificationPlugin {

        private final String pluginId;

        private StubPlugin(String pluginId) {
            this.pluginId = pluginId;
        }

        @Override
        public String notificationPluginId() {
            return pluginId;
        }

        @Override
        public String displayName() {
            return "Stub " + pluginId;
        }

        @Override
        public void send(NotificationPluginInstanceView instance, NotificationMessage message) {
            // 注册表测试不执行发送。
        }
    }
}
