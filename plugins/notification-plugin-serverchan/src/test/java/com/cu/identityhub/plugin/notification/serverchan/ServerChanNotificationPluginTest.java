package com.cu.identityhub.plugin.notification.serverchan;

import com.cu.identityhub.plugin.notification.core.SystemNotificationPlugin;
import com.cu.identityhub.plugin.notification.core.UserNotificationPlugin;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginInstanceView;
import com.cu.identityhub.plugin.notification.core.model.SystemNotificationMessage;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * 验证 ServerChan 插件的元数据、能力声明、发送委托和配置失败行为。
 *
 * @author kewen
 * @since 2026-12-09
 */
class ServerChanNotificationPluginTest {

    /** 测试实例业务标识。 */
    private static final String INSTANCE_ID = "serverchan-primary";

    /** 合法实例配置，包含标签。 */
    private static final String ATTRIBUTES = """
            {"sendKey":"scx-10001-AbCdEfGhIjKlMnOpQrStUvWx","tags":["prod"]}
            """;

    @Test
    void exposesPluginMetadataAndSystemOnlyCapability() {
        ServerChanNotificationPlugin plugin =
                new ServerChanNotificationPlugin(new RecordingSender());

        assertThat(plugin.notificationPluginId()).isEqualTo("system_notify_serverchan");
        assertThat(plugin.displayName()).isEqualTo("ServerChan");
        assertThat(plugin.requiresSystemRecipient()).isFalse();
        assertThat(plugin).isInstanceOf(SystemNotificationPlugin.class);
        assertThat(plugin).isNotInstanceOf(UserNotificationPlugin.class);
    }

    @Test
    void parsesInstanceConfigAndDelegatesSend() {
        RecordingSender sender = new RecordingSender();
        ServerChanNotificationPlugin plugin = new ServerChanNotificationPlugin(sender);
        SystemNotificationMessage message =
                new SystemNotificationMessage("ignored@example.com", "标题", "正文");

        plugin.send(instance(ATTRIBUTES), message);

        assertThat(sender.calls).isEqualTo(1);
        assertThat(sender.lastConfig.getUid()).isEqualTo("10001");
        assertThat(sender.lastConfig.getTags()).containsExactly("prod");
        assertThat(sender.lastMessage).isSameAs(message);
    }

    @Test
    void rejectsInvalidInstanceConfigWithoutCallingSender() {
        RecordingSender sender = new RecordingSender();
        ServerChanNotificationPlugin plugin = new ServerChanNotificationPlugin(sender);

        NotificationPluginException exception = catchThrowableOfType(
                () -> plugin.send(instance("{\"sendKey\":\"scx-10001-tooShort\"}"),
                        new SystemNotificationMessage(null, "标题", "正文")),
                NotificationPluginException.class);

        assertThat(exception).isNotNull();
        assertThat(exception.getCode()).isEqualTo("INVALID_NOTIFICATION_SOURCE_CONFIG");
        assertThat(exception.getMessage() == null ? "" : exception.getMessage())
                .doesNotContain("scx-");
        assertThat(sender.calls).isZero();
    }

    private NotificationPluginInstanceView instance(String attributes) {
        return new NotificationPluginInstanceView(
                INSTANCE_ID, "system_notify_serverchan", "ServerChan Primary", attributes);
    }

    private static final class RecordingSender implements ServerChanSender {

        /** 调用次数，用于验证配置失败时不触发发送。 */
        private int calls;

        /** 最后一次发送使用的配置。 */
        private ServerChanConfig lastConfig;

        /** 最后一次发送的消息。 */
        private SystemNotificationMessage lastMessage;

        @Override
        public void send(ServerChanConfig config, SystemNotificationMessage message) {
            this.calls++;
            this.lastConfig = config;
            this.lastMessage = message;
        }
    }
}
