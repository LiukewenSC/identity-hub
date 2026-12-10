package com.cu.sso.server.authentication.integration;

import com.cu.sso.notification.core.DefaultNotificationPluginRegistry;
import com.cu.sso.notification.core.UserNotificationPlugin;
import com.cu.sso.notification.core.model.NotificationPluginErrors;
import com.cu.sso.notification.core.model.NotificationPluginException;
import com.cu.sso.notification.core.model.NotificationPluginInstanceView;
import com.cu.sso.notification.core.model.UserNotificationMessage;
import com.cu.sso.notification.runtime.domain.NotificationPluginInstanceBo;
import com.cu.sso.notification.runtime.repository.NotificationPluginInstanceRepository;
import com.cu.sso.notification.runtime.service.DefaultNotificationInstanceResolver;
import com.cu.sso.notification.runtime.service.NotificationInstanceResolver;
import com.cu.sso.plugin.core.exception.AuthenticationException;
import com.cu.sso.plugin.core.exception.AuthenticationPluginErrors;
import com.cu.sso.plugin.core.model.AuthTraceView;
import com.cu.sso.plugin.core.model.AuthenticationPluginInstanceView;
import com.cu.sso.plugin.core.model.SendVerificationCodeRequest;
import com.cu.sso.plugin.core.model.VerifyVerificationCodeRequest;
import com.cu.sso.plugin.email.DelegateEmailCodeSender;
import com.cu.sso.plugin.email.EmailCodeChallenge;
import com.cu.sso.plugin.email.EmailCodeChallengeStore;
import com.cu.sso.plugin.email.EmailCodeGenerator;
import com.cu.sso.plugin.email.EmailCodeHasher;
import com.cu.sso.plugin.email.EmailCodeMessage;
import com.cu.sso.plugin.email.EmailCodePlugin;
import com.cu.sso.plugin.email.EmailCodePluginConfig;
import com.cu.sso.plugin.email.EmailCodeSender;
import com.cu.sso.plugin.notification.bridge.AuthenticationNotificationBridge;
import com.cu.sso.user.directory.UserDirectory;
import com.cu.sso.user.directory.UserView;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证邮件验证码 notification 模式完整链路：认证插件路由 -> 统一桥接 ->
 * 通知运行时启用实例 + 注册表 -> 邮件通知插件，并验证 fail-closed 与挑战清理。
 *
 * @author kewen
 * @since 2026-12-09
 */
class EmailCodeNotificationIntegrationTest {

    private static final String INSTANCE_ID = "email-code";

    private static final String PLUGIN_ID = EmailCodePlugin.SYSTEM_PLUGIN_EMAIL_CODE;

    private static final Clock CLOCK = Clock.fixed(Instant.ofEpochSecond(1000), ZoneOffset.UTC);

    private final InMemoryNotificationInstanceRepository instances =
            new InMemoryNotificationInstanceRepository();

    private final FakeEmailNotificationPlugin notificationPlugin =
            new FakeEmailNotificationPlugin();

    private final FakeUserDirectory users = new FakeUserDirectory();

    private final InMemoryChallengeStore challenges = new InMemoryChallengeStore();

    @Test
    void sendsVerificationCodeThroughNotificationChannel() {
        instances.insert(enabledNotificationInstance());
        users.add(user("admin@example.com"));
        EmailCodePlugin plugin = plugin();

        int resendAfter = plugin.sendCode(
                sendRequest("admin@example.com"), traceView());

        assertThat(resendAfter).isEqualTo(60);
        assertThat(notificationPlugin.lastMessage).isNotNull();
        assertThat(notificationPlugin.lastMessage.recipient()).isEqualTo("admin@example.com");
        assertThat(notificationPlugin.lastMessage.title()).isEqualTo("Login code");
        assertThat(notificationPlugin.lastMessage.content()).matches("(?s).*\\d{6}.*");
        assertThat(challenges.findByTraceId("trace-1")).isPresent();
    }

    @Test
    void failsClosedWhenNotificationSourceNotEnabled() {
        users.add(user("admin@example.com"));
        EmailCodePlugin plugin = plugin();

        assertThatThrownBy(() -> plugin.sendCode(
                sendRequest("admin@example.com"), traceView()))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo(AuthenticationPluginErrors.NOTIFICATION_CHANNEL_NOT_CONFIGURED.code()));
        assertThat(notificationPlugin.lastMessage).isNull();
        assertThat(challenges.findByTraceId("trace-1")).isEmpty();
    }

    @Test
    void failsClosedWhenNotificationPluginNotLoaded() {
        instances.insert(enabledNotificationInstance());
        users.add(user("admin@example.com"));
        EmailCodePlugin plugin = pluginWithoutNotificationPlugin();

        assertThatThrownBy(() -> plugin.sendCode(
                sendRequest("admin@example.com"), traceView()))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo(AuthenticationPluginErrors.NOTIFICATION_CHANNEL_NOT_CONFIGURED.code()));
        assertThat(challenges.findByTraceId("trace-1")).isEmpty();
    }

    @Test
    void removesChallengeWhenNotificationSendFails() {
        instances.insert(enabledNotificationInstance());
        users.add(user("admin@example.com"));
        notificationPlugin.failure = NotificationPluginException.sendFailed(
                NotificationPluginErrors.SEND_FAILED);
        EmailCodePlugin plugin = plugin();

        assertThatThrownBy(() -> plugin.sendCode(
                sendRequest("admin@example.com"), traceView()))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo(AuthenticationPluginErrors.EMAIL_SEND_FAILED.code()));
        assertThat(challenges.findByTraceId("trace-1")).isEmpty();
    }

    private EmailCodePlugin plugin() {
        return pluginWith(new DefaultNotificationPluginRegistry(List.of(notificationPlugin)));
    }

    private EmailCodePlugin pluginWithoutNotificationPlugin() {
        return pluginWith(new DefaultNotificationPluginRegistry(List.of()));
    }

    private EmailCodePlugin pluginWith(DefaultNotificationPluginRegistry registry) {
        NotificationInstanceResolver resolver = new DefaultNotificationInstanceResolver(instances);
        AuthenticationNotificationBridge bridge = new AuthenticationNotificationBridge(resolver, registry);
        DelegateEmailCodeSender sender = new DelegateEmailCodeSender(
                new AssertingOwnSender(), bridge);
        return new EmailCodePlugin(users, challenges, new EmailCodeGenerator(),
                new EmailCodeHasher(), sender, CLOCK);
    }

    private NotificationPluginInstanceBo enabledNotificationInstance() {
        NotificationPluginInstanceBo instance = new NotificationPluginInstanceBo();
        instance.setNotificationPluginInstanceId("email-primary");
        instance.setNotificationPluginId("system_notify_email");
        instance.setName("Email Primary");
        instance.setEnabled(true);
        instance.setNotificationPluginAttributes("{}");
        return instance;
    }

    private SendVerificationCodeRequest sendRequest(String email) {
        return new SendVerificationCodeRequest(instanceView(), email);
    }

    private AuthenticationPluginInstanceView instanceView() {
        return new AuthenticationPluginInstanceView(INSTANCE_ID, PLUGIN_ID, "Email Login", """
                {
                  "deliveryMode": "notification",
                  "subject": "Login code",
                  "codeLength": 6,
                  "codeTtlSeconds": 300,
                  "resendIntervalSeconds": 60,
                  "maxAttempts": 5
                }
                """);
    }

    private AuthTraceView traceView() {
        return new AuthTraceView("trace-1", "login-1", INSTANCE_ID, null, 1000, 2000);
    }

    private UserView user(String email) {
        return new UserView(1L, "E1", "admin", "Admin", email, null, true, false, false);
    }

    /** 通知插件替身：捕获最后一次用户通知，并可注入发送失败。 */
    private static final class FakeEmailNotificationPlugin implements UserNotificationPlugin {

        private NotificationPluginException failure;

        private UserNotificationMessage lastMessage;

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
            if (failure != null) {
                throw failure;
            }
            this.lastMessage = message;
        }
    }

    /** 用户目录替身。 */
    private static final class FakeUserDirectory implements UserDirectory {

        private final Map<String, UserView> users = new HashMap<>();

        private void add(UserView user) {
            users.put(user.getEmail(), user);
        }

        @Override
        public Optional<UserView> findByUsername(String username) {
            return users.values().stream().filter(user -> user.getUsername().equals(username)).findFirst();
        }

        @Override
        public Optional<UserView> findById(long id) {
            return users.values().stream().filter(user -> user.getId() == id).findFirst();
        }

        @Override
        public Optional<UserView> findByEmployeeNo(String employeeNo) {
            return users.values().stream().filter(user -> user.getEmployeeNo().equals(employeeNo)).findFirst();
        }

        @Override
        public Optional<UserView> findByEmail(String email) {
            return Optional.ofNullable(users.get(email));
        }

        @Override
        public Optional<UserView> findByPhone(String phone) {
            return users.values().stream().filter(user -> phone != null && phone.equals(user.getPhone())).findFirst();
        }
    }

    /** 挑战 Store 替身，行为与 scoped cache 实现保持一致。 */
    private static final class InMemoryChallengeStore implements EmailCodeChallengeStore {

        private final Map<String, EmailCodeChallenge> challenges = new HashMap<>();

        @Override
        public void saveOrReplace(EmailCodeChallenge challenge) {
            challenges.put(challenge.getTraceId(), challenge);
        }

        @Override
        public Optional<EmailCodeChallenge> findByTraceId(String traceId) {
            return Optional.ofNullable(challenges.get(traceId));
        }

        @Override
        public int incrementAttempts(String traceId, int maxAttempts, long now) {
            EmailCodeChallenge challenge = challenges.get(traceId);
            if (challenge == null || challenge.getConsumedAt() != null || challenge.getExpiresAt() <= now) {
                return 0;
            }
            challenge.setAttempts(challenge.getAttempts() + 1);
            if (challenge.getAttempts() >= maxAttempts) {
                challenge.setConsumedAt(now);
            }
            return 1;
        }

        @Override
        public int consume(String traceId, long now) {
            EmailCodeChallenge challenge = challenges.get(traceId);
            if (challenge == null || challenge.getConsumedAt() != null || challenge.getExpiresAt() <= now) {
                return 0;
            }
            challenge.setConsumedAt(now);
            return 1;
        }

        @Override
        public void deleteByTraceId(String traceId) {
            challenges.remove(traceId);
        }
    }

    /** own 模式发送器替身：notification 模式不应调用它。 */
    private static final class AssertingOwnSender implements EmailCodeSender {

        @Override
        public void send(EmailCodePluginConfig config, EmailCodeMessage message) {
            throw new AssertionError("own SMTP sender must not be used in notification mode");
        }
    }

    /** 内存通知实例仓储。 */
    private static final class InMemoryNotificationInstanceRepository
            implements NotificationPluginInstanceRepository {

        private final Map<String, NotificationPluginInstanceBo> byInstanceId = new LinkedHashMap<>();

        @Override
        public List<NotificationPluginInstanceBo> findAllIncludingDisabled() {
            return List.copyOf(byInstanceId.values());
        }

        @Override
        public Optional<NotificationPluginInstanceBo> findByInstanceIdIncludingDisabled(
                String notificationPluginInstanceId) {
            return Optional.ofNullable(byInstanceId.get(notificationPluginInstanceId));
        }

        @Override
        public Optional<NotificationPluginInstanceBo> findEnabledByPluginId(String notificationPluginId) {
            return byInstanceId.values().stream()
                    .filter(NotificationPluginInstanceBo::isEnabled)
                    .filter(instance -> instance.getNotificationPluginId().equals(notificationPluginId))
                    .findFirst();
        }

        @Override
        public boolean existsByInstanceId(String notificationPluginInstanceId) {
            return byInstanceId.containsKey(notificationPluginInstanceId);
        }

        @Override
        public void insert(NotificationPluginInstanceBo instance) {
            byInstanceId.put(instance.getNotificationPluginInstanceId(), instance);
        }

        @Override
        public void update(NotificationPluginInstanceBo instance) {
            byInstanceId.put(instance.getNotificationPluginInstanceId(), instance);
        }

        @Override
        public void updateEnabled(String notificationPluginInstanceId, boolean enabled) {
            NotificationPluginInstanceBo instance = byInstanceId.get(notificationPluginInstanceId);
            if (instance != null) {
                instance.setEnabled(enabled);
            }
        }

        @Override
        public void deleteByInstanceId(String notificationPluginInstanceId) {
            byInstanceId.remove(notificationPluginInstanceId);
        }
    }

}
