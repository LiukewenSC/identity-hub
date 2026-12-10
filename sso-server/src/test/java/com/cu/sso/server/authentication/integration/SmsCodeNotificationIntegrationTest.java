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
import com.cu.sso.plugin.notification.bridge.AuthenticationNotificationBridge;
import com.cu.sso.plugin.sms.DelegateSmsCodeSender;
import com.cu.sso.plugin.sms.PhoneNumberNormalizer;
import com.cu.sso.plugin.sms.SmsCodeChallenge;
import com.cu.sso.plugin.sms.SmsCodeChallengeStore;
import com.cu.sso.plugin.sms.SmsCodeGenerator;
import com.cu.sso.plugin.sms.SmsCodeHasher;
import com.cu.sso.plugin.sms.SmsCodeMessage;
import com.cu.sso.plugin.sms.SmsCodePlugin;
import com.cu.sso.plugin.sms.SmsCodePluginConfig;
import com.cu.sso.plugin.sms.SmsCodeSender;
import com.cu.sso.user.directory.UserDirectory;
import com.cu.sso.user.directory.UserView;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证短信验证码 notification 模式完整链路：认证源先按 phoneRegion 归一化手机号，
 * 再通过统一桥接、通知运行时启用实例和注册表交由通知渠道投递；
 * 无启用实例和发送失败时 fail-closed。
 *
 * @author kewen
 * @since 2026-12-09
 */
class SmsCodeNotificationIntegrationTest {

    private static final String INSTANCE_ID = "sms-code";

    private static final String PLUGIN_ID = SmsCodePlugin.SYSTEM_PLUGIN_SMS_CODE;

    private static final Clock CLOCK = Clock.fixed(Instant.ofEpochSecond(1000), ZoneOffset.UTC);

    private final NotificationPluginInstanceRepository instances =
            mock(NotificationPluginInstanceRepository.class);

    private final FakeSmsNotificationPlugin notificationPlugin =
            new FakeSmsNotificationPlugin();

    private final FakeUserDirectory users = new FakeUserDirectory();

    private final InMemoryChallengeStore challenges = new InMemoryChallengeStore();

    @Test
    void normalizesPhoneAndSendsThroughNotificationChannel() {
        when(instances.findEnabledByPluginId("system_notify_sms"))
                .thenReturn(Optional.of(enabledNotificationInstance()));
        users.add(user("13800000001"));
        SmsCodePlugin plugin = plugin();

        int resendAfter = plugin.sendCode(
                sendRequest("+86 138-0000-0001"), traceView());

        assertThat(resendAfter).isEqualTo(60);
        assertThat(notificationPlugin.lastMessage).isNotNull();
        assertThat(notificationPlugin.lastMessage.recipient()).isEqualTo("13800000001");
        assertThat(notificationPlugin.lastMessage.content()).matches("(?s).*\\d{6}.*");
        assertThat(challenges.findByTraceId("trace-1")).isPresent();
    }

    @Test
    void failsClosedWhenNotificationSourceNotEnabled() {
        when(instances.findEnabledByPluginId("system_notify_sms")).thenReturn(Optional.empty());
        users.add(user("13800000001"));
        SmsCodePlugin plugin = plugin();

        assertThatThrownBy(() -> plugin.sendCode(
                sendRequest("13800000001"), traceView()))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo(AuthenticationPluginErrors.NOTIFICATION_CHANNEL_NOT_CONFIGURED.code()));
        assertThat(notificationPlugin.lastMessage).isNull();
        assertThat(challenges.findByTraceId("trace-1")).isEmpty();
    }

    @Test
    void failsClosedWhenNotificationPluginNotLoaded() {
        when(instances.findEnabledByPluginId("system_notify_sms"))
                .thenReturn(Optional.of(enabledNotificationInstance()));
        users.add(user("13800000001"));
        SmsCodePlugin plugin = pluginWithoutNotificationPlugin();

        assertThatThrownBy(() -> plugin.sendCode(
                sendRequest("13800000001"), traceView()))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo(AuthenticationPluginErrors.NOTIFICATION_CHANNEL_NOT_CONFIGURED.code()));
        assertThat(challenges.findByTraceId("trace-1")).isEmpty();
    }

    @Test
    void removesChallengeWhenNotificationSendFails() {
        when(instances.findEnabledByPluginId("system_notify_sms"))
                .thenReturn(Optional.of(enabledNotificationInstance()));
        users.add(user("13800000001"));
        notificationPlugin.failure = NotificationPluginException.sendFailed(
                NotificationPluginErrors.SEND_FAILED);
        SmsCodePlugin plugin = plugin();

        assertThatThrownBy(() -> plugin.sendCode(
                sendRequest("13800000001"), traceView()))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo(AuthenticationPluginErrors.SMS_SEND_FAILED.code()));
        assertThat(challenges.findByTraceId("trace-1")).isEmpty();
    }

    private SmsCodePlugin plugin() {
        return pluginWith(new DefaultNotificationPluginRegistry(List.of(notificationPlugin)));
    }

    private SmsCodePlugin pluginWithoutNotificationPlugin() {
        return pluginWith(new DefaultNotificationPluginRegistry(List.of()));
    }

    private SmsCodePlugin pluginWith(DefaultNotificationPluginRegistry registry) {
        NotificationInstanceResolver resolver = new DefaultNotificationInstanceResolver(instances);
        AuthenticationNotificationBridge bridge = new AuthenticationNotificationBridge(resolver, registry);
        DelegateSmsCodeSender sender = new DelegateSmsCodeSender(
                new AssertingOwnSender(), bridge);
        return new SmsCodePlugin(users, challenges, new SmsCodeGenerator(),
                new SmsCodeHasher(), sender, new PhoneNumberNormalizer(), CLOCK);
    }

    private NotificationPluginInstanceBo enabledNotificationInstance() {
        NotificationPluginInstanceBo instance = new NotificationPluginInstanceBo();
        instance.setNotificationPluginInstanceId("sms-mock");
        instance.setNotificationPluginId("system_notify_sms");
        instance.setName("SMS Mock");
        instance.setEnabled(true);
        instance.setNotificationPluginAttributes("{\"provider\":\"mock\"}");
        return instance;
    }

    private SendVerificationCodeRequest sendRequest(String phone) {
        return new SendVerificationCodeRequest(instanceView(), phone);
    }

    private AuthenticationPluginInstanceView instanceView() {
        return new AuthenticationPluginInstanceView(INSTANCE_ID, PLUGIN_ID, "SMS Login", """
                {
                  "deliveryMode": "notification",
                  "phoneRegion": "CN",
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

    private UserView user(String phone) {
        return new UserView(1L, "E1", "admin", "Admin", "admin@example.com", phone,
                true, false, false);
    }

    /** 通知插件替身：捕获最后一次用户通知，并可注入发送失败。 */
    private static final class FakeSmsNotificationPlugin implements UserNotificationPlugin {

        private NotificationPluginException failure;

        private UserNotificationMessage lastMessage;

        @Override
        public String notificationPluginId() {
            return "system_notify_sms";
        }

        @Override
        public String displayName() {
            return "SMS";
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
            users.put(user.getPhone(), user);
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
            return users.values().stream().filter(user -> user.getEmail().equals(email)).findFirst();
        }

        @Override
        public Optional<UserView> findByPhone(String phone) {
            return Optional.ofNullable(users.get(phone));
        }
    }

    /** 挑战 Store 替身，覆盖短信插件的发送计数与消费行为。 */
    private static final class InMemoryChallengeStore implements SmsCodeChallengeStore {

        private final Map<String, SmsCodeChallenge> challenges = new HashMap<>();

        private final List<SendRecord> sends = new java.util.ArrayList<>();

        @Override
        public void saveOrReplace(SmsCodeChallenge challenge) {
            challenges.put(challenge.getTraceId(), challenge);
        }

        @Override
        public Optional<SmsCodeChallenge> findByTraceId(String traceId) {
            return Optional.ofNullable(challenges.get(traceId));
        }

        @Override
        public int incrementAttempts(String traceId, int maxAttempts, long now) {
            SmsCodeChallenge challenge = challenges.get(traceId);
            if (challenge == null || challenge.getConsumedAt() != null
                    || challenge.getExpiresAt() <= now) {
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
            SmsCodeChallenge challenge = challenges.get(traceId);
            if (challenge == null || challenge.getConsumedAt() != null
                    || challenge.getExpiresAt() <= now) {
                return 0;
            }
            challenge.setConsumedAt(now);
            return 1;
        }

        @Override
        public void deleteByTraceId(String traceId) {
            challenges.remove(traceId);
            sends.removeIf(record -> traceId.equals(record.traceId()));
        }

        @Override
        public long latestSentAtByPhone(String phone) {
            return challenges.values().stream()
                    .filter(challenge -> phone.equals(challenge.getPhone()))
                    .mapToLong(SmsCodeChallenge::getLastSentAt)
                    .max()
                    .orElse(0);
        }

        @Override
        public long countByPhoneSince(String authenticationPluginInstanceId, String phone, long since) {
            return sends.stream()
                    .filter(record -> authenticationPluginInstanceId.equals(record.instanceId())
                            && phone.equals(record.phone()) && record.sentAt() >= since)
                    .count();
        }

        @Override
        public long countSince(String authenticationPluginInstanceId, long since) {
            return sends.stream()
                    .filter(record -> authenticationPluginInstanceId.equals(record.instanceId())
                            && record.sentAt() >= since)
                    .count();
        }

        @Override
        public void recordSend(String authenticationPluginInstanceId, String phone, long now) {
            sends.add(new SendRecord(authenticationPluginInstanceId, null, phone, now));
        }

        private record SendRecord(String instanceId, String traceId, String phone, long sentAt) {
        }
    }

    /** own 模式发送器替身：notification 模式不应调用它。 */
    private static final class AssertingOwnSender implements SmsCodeSender {

        @Override
        public void send(SmsCodePluginConfig config, SmsCodeMessage message) {
            throw new AssertionError("own mock sender must not be used in notification mode");
        }
    }
}
