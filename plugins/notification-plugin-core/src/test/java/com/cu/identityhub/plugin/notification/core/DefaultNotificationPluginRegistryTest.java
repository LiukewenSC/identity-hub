package com.cu.identityhub.plugin.notification.core;

import com.cu.identityhub.plugin.notification.core.model.NotificationPluginInstanceView;
import com.cu.identityhub.plugin.notification.core.model.SystemNotificationMessage;
import com.cu.identityhub.plugin.notification.core.model.UserNotificationMessage;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 通知插件注册表契约测试：验证按插件标识查找、覆盖注册、能力接口校验和全量返回。
 *
 * @author kewen
 * @since 2026-12-07
 */
class DefaultNotificationPluginRegistryTest {

    @Test
    void findsPluginByNotificationPluginId() {
        StubUserPlugin email = new StubUserPlugin("system_notify_email");
        DefaultNotificationPluginRegistry registry = new DefaultNotificationPluginRegistry(List.of(email));

        assertEquals(Optional.of(email), registry.findByNotificationPluginId("system_notify_email"));
        assertTrue(registry.findByNotificationPluginId("missing").isEmpty());
    }

    @Test
    void replacesPluginWithSameNotificationPluginId() {
        DefaultNotificationPluginRegistry registry = new DefaultNotificationPluginRegistry(List.of());
        registry.register(new StubUserPlugin("system_notify_sms"));
        StubUserPlugin replacement = new StubUserPlugin("system_notify_sms");
        registry.register(replacement);

        assertEquals(1, registry.getAllPlugins().size());
        assertSame(replacement, registry.findByNotificationPluginId("system_notify_sms").orElseThrow());
    }

    @Test
    void returnsAllRegisteredPlugins() {
        StubUserPlugin email = new StubUserPlugin("system_notify_email");
        StubUserPlugin sms = new StubUserPlugin("system_notify_sms");
        DefaultNotificationPluginRegistry registry = new DefaultNotificationPluginRegistry(List.of(email, sms));

        assertTrue(registry.getAllPlugins().containsAll(List.of(email, sms)));
        assertEquals(2, registry.getAllPlugins().size());
    }

    @Test
    void acceptsSystemOnlyPlugin() {
        StubSystemPlugin serverChan = new StubSystemPlugin("notify_serverchan");
        DefaultNotificationPluginRegistry registry = new DefaultNotificationPluginRegistry(List.of(serverChan));

        assertEquals(Optional.of(serverChan), registry.findByNotificationPluginId("notify_serverchan"));
    }

    @Test
    void acceptsPluginImplementingBothCapabilities() {
        DualCapabilityPlugin plugin = new DualCapabilityPlugin("system_notify_email");
        DefaultNotificationPluginRegistry registry = new DefaultNotificationPluginRegistry(List.of(plugin));

        assertEquals(Optional.of(plugin), registry.findByNotificationPluginId("system_notify_email"));
    }

    @Test
    void rejectsPluginWithoutNotificationCapability() {
        MetadataOnlyPlugin plugin = new MetadataOnlyPlugin("metadata_only");

        assertThrows(IllegalArgumentException.class,
                () -> new DefaultNotificationPluginRegistry(List.of(plugin)));
    }

    /** 注册表测试用的最小用户通知插件实现。 */
    private static final class StubUserPlugin implements UserNotificationPlugin {

        private final String pluginId;

        private StubUserPlugin(String pluginId) {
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
        public void send(NotificationPluginInstanceView instance, UserNotificationMessage message) {
            // 注册表测试不执行发送。
        }
    }

    /** 注册表测试用的最小系统通知插件实现。 */
    private static final class StubSystemPlugin implements SystemNotificationPlugin {

        private final String pluginId;

        private StubSystemPlugin(String pluginId) {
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
        public void send(NotificationPluginInstanceView instance, SystemNotificationMessage message) {
            // 注册表测试不执行发送。
        }
    }

    /** 同时实现两类能力的插件测试替身。 */
    private static final class DualCapabilityPlugin
            implements UserNotificationPlugin, SystemNotificationPlugin {

        private final String pluginId;

        private DualCapabilityPlugin(String pluginId) {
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
        public void send(NotificationPluginInstanceView instance, UserNotificationMessage message) {
            // 注册表测试不执行发送。
        }

        @Override
        public void send(NotificationPluginInstanceView instance, SystemNotificationMessage message) {
            // 注册表测试不执行发送。
        }
    }

    /** 只提供元数据、未声明任何通知能力的插件。 */
    private static final class MetadataOnlyPlugin implements NotificationPlugin {

        private final String pluginId;

        private MetadataOnlyPlugin(String pluginId) {
            this.pluginId = pluginId;
        }

        @Override
        public String notificationPluginId() {
            return pluginId;
        }

        @Override
        public String displayName() {
            return "Metadata " + pluginId;
        }
    }
}
