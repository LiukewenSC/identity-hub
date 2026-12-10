package com.cu.sso.plugin.notification.bridge;

import com.cu.sso.notification.core.DefaultNotificationPluginRegistry;
import com.cu.sso.notification.core.NotificationPluginRegistry;
import com.cu.sso.notification.core.SystemNotificationPlugin;
import com.cu.sso.notification.core.UserNotificationPlugin;
import com.cu.sso.notification.core.model.NotificationPluginErrors;
import com.cu.sso.notification.core.model.NotificationPluginException;
import com.cu.sso.notification.core.model.NotificationPluginInstanceView;
import com.cu.sso.notification.core.model.SystemNotificationMessage;
import com.cu.sso.notification.core.model.UserNotificationMessage;
import com.cu.sso.notification.runtime.service.NotificationInstanceResolver;
import com.cu.sso.plugin.core.exception.AuthenticationException;
import com.cu.sso.plugin.core.exception.AuthenticationPluginErrors;
import com.cu.sso.plugin.email.EmailCodeMessage;
import com.cu.sso.plugin.sms.SmsCodeMessage;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证统一桥接的邮件/短信分发、启用实例解析和通知错误到认证错误的映射。
 *
 * @author kewen
 * @since 2026-12-10
 */
class AuthenticationNotificationBridgeTest {

    private final FakeUserPlugin emailPlugin = new FakeUserPlugin("system_notify_email");

    private final FakeUserPlugin smsPlugin = new FakeUserPlugin("system_notify_sms");

    @Test
    void sendsEmailThroughEnabledNotificationPlugin() {
        AuthenticationNotificationBridge bridge = bridge(view("email-primary", "system_notify_email"));

        bridge.send(new EmailCodeMessage("user@example.com", "Login code", "123456"));

        assertThat(emailPlugin.lastInstance.getNotificationPluginInstanceId()).isEqualTo("email-primary");
        assertThat(emailPlugin.lastMessage.recipient()).isEqualTo("user@example.com");
        assertThat(emailPlugin.lastMessage.title()).isEqualTo("Login code");
        assertThat(emailPlugin.lastMessage.content()).isEqualTo("123456");
        assertThat(smsPlugin.lastMessage).isNull();
    }

    @Test
    void sendsSmsThroughEnabledNotificationPlugin() {
        AuthenticationNotificationBridge bridge = bridge(view("sms-primary", "system_notify_sms"));

        bridge.send(new SmsCodeMessage("13800000001", "123456", 2000, "trace-1", "Code 123456"));

        assertThat(smsPlugin.lastInstance.getNotificationPluginInstanceId()).isEqualTo("sms-primary");
        assertThat(smsPlugin.lastMessage.recipient()).isEqualTo("13800000001");
        assertThat(smsPlugin.lastMessage.title()).isNull();
        assertThat(smsPlugin.lastMessage.content()).isEqualTo("Code 123456");
        assertThat(emailPlugin.lastMessage).isNull();
    }

    @Test
    void failsClosedWhenNoEnabledInstance() {
        AuthenticationNotificationBridge bridge = bridge(null);

        assertThatThrownBy(() -> bridge.send(new EmailCodeMessage(
                "user@example.com", "Login code", "123456")))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo(AuthenticationPluginErrors.NOTIFICATION_CHANNEL_NOT_CONFIGURED.code()));
    }

    @Test
    void failsClosedWhenNotificationPluginNotLoaded() {
        AuthenticationNotificationBridge bridge = new AuthenticationNotificationBridge(
                pluginId -> Optional.of(view("email-primary", "system_notify_email")),
                new DefaultNotificationPluginRegistry(List.of()));

        assertThatThrownBy(() -> bridge.send(new EmailCodeMessage(
                "user@example.com", "Login code", "123456")))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo(AuthenticationPluginErrors.NOTIFICATION_CHANNEL_NOT_CONFIGURED.code()));
    }

    @Test
    void failsClosedWhenPluginDoesNotSupportUserNotifications() {
        AuthenticationNotificationBridge bridge = new AuthenticationNotificationBridge(
                pluginId -> Optional.of(view("email-primary", "system_notify_email")),
                new DefaultNotificationPluginRegistry(List.of(new FakeSystemPlugin("system_notify_email"))));

        assertThatThrownBy(() -> bridge.send(new EmailCodeMessage(
                "user@example.com", "Login code", "123456")))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo(AuthenticationPluginErrors.NOTIFICATION_CHANNEL_NOT_CONFIGURED.code()));
    }

    @Test
    void mapsInvalidEmailRecipient() {
        emailPlugin.failure = NotificationPluginException.invalidRecipient(NotificationPluginErrors.INVALID_RECIPIENT);

        assertAuthFailure(new EmailCodeMessage("bad", "Login code", "123456"),
                AuthenticationPluginErrors.INVALID_EMAIL_ADDRESS.code());
    }

    @Test
    void mapsInvalidSmsRecipient() {
        smsPlugin.failure = NotificationPluginException.invalidRecipient(NotificationPluginErrors.INVALID_RECIPIENT);

        assertAuthFailure(new SmsCodeMessage("bad", "123456", 2000, "trace-1", "Code"),
                AuthenticationPluginErrors.INVALID_PHONE_NUMBER.code());
    }

    @Test
    void mapsEmailSendFailure() {
        emailPlugin.failure = NotificationPluginException.sendFailed(NotificationPluginErrors.SEND_FAILED);

        assertAuthFailure(new EmailCodeMessage("user@example.com", "Login code", "123456"),
                AuthenticationPluginErrors.EMAIL_SEND_FAILED.code());
    }

    @Test
    void mapsSmsSendFailure() {
        smsPlugin.failure = NotificationPluginException.sendFailed(NotificationPluginErrors.SEND_FAILED);

        assertAuthFailure(new SmsCodeMessage("13800000001", "123456", 2000, "trace-1", "Code"),
                AuthenticationPluginErrors.SMS_SEND_FAILED.code());
    }

    @Test
    void mapsUnexpectedRuntimeFailureToSendFailed() {
        emailPlugin.runtimeFailure = new IllegalStateException("unexpected");

        assertAuthFailure(new EmailCodeMessage("user@example.com", "Login code", "123456"),
                AuthenticationPluginErrors.EMAIL_SEND_FAILED.code());
    }

    private void assertAuthFailure(EmailCodeMessage message, String expectedCode) {
        AuthenticationNotificationBridge bridge = bridge(view("email-primary", "system_notify_email"));
        assertThatThrownBy(() -> bridge.send(message))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo(expectedCode));
    }

    private void assertAuthFailure(SmsCodeMessage message, String expectedCode) {
        AuthenticationNotificationBridge bridge = bridge(view("sms-primary", "system_notify_sms"));
        assertThatThrownBy(() -> bridge.send(message))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo(expectedCode));
    }

    private AuthenticationNotificationBridge bridge(NotificationPluginInstanceView emailView) {
        NotificationInstanceResolver resolver = pluginId -> {
            if ("system_notify_email".equals(pluginId)) {
                return Optional.ofNullable(emailView);
            }
            if ("system_notify_sms".equals(pluginId)) {
                return Optional.of(view("sms-primary", "system_notify_sms"));
            }
            return Optional.empty();
        };
        NotificationPluginRegistry registry = new DefaultNotificationPluginRegistry(
                List.of(emailPlugin, smsPlugin));
        return new AuthenticationNotificationBridge(resolver, registry);
    }

    private NotificationPluginInstanceView view(String instanceId, String pluginId) {
        return new NotificationPluginInstanceView(instanceId, pluginId, instanceId, "{}");
    }

    private static final class FakeUserPlugin implements UserNotificationPlugin {

        private final String pluginId;

        private NotificationPluginException failure;

        private RuntimeException runtimeFailure;

        private NotificationPluginInstanceView lastInstance;

        private UserNotificationMessage lastMessage;

        private FakeUserPlugin(String pluginId) {
            this.pluginId = pluginId;
        }

        @Override
        public String notificationPluginId() {
            return pluginId;
        }

        @Override
        public String displayName() {
            return pluginId;
        }

        @Override
        public void send(NotificationPluginInstanceView instance, UserNotificationMessage message) {
            this.lastInstance = instance;
            this.lastMessage = message;
            if (runtimeFailure != null) {
                throw runtimeFailure;
            }
            if (failure != null) {
                throw failure;
            }
        }
    }

    private static final class FakeSystemPlugin implements SystemNotificationPlugin {

        private final String pluginId;

        private FakeSystemPlugin(String pluginId) {
            this.pluginId = pluginId;
        }

        @Override
        public String notificationPluginId() {
            return pluginId;
        }

        @Override
        public String displayName() {
            return pluginId;
        }

        @Override
        public boolean requiresSystemRecipient() {
            return false;
        }

        @Override
        public void send(NotificationPluginInstanceView instance, SystemNotificationMessage message) {
        }
    }
}
