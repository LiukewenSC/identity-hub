package com.cu.sso.plugin.sms;

import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.plugin.core.model.AuthenticationPluginInstanceView;
import com.cu.sso.plugin.core.model.AuthTraceView;
import com.cu.sso.plugin.core.model.PluginErrorCode;
import com.cu.sso.plugin.core.model.VerificationCodeRequest;
import com.cu.sso.user.directory.UserView;
import com.cu.sso.user.directory.UserDirectory;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证短信验证码插件的发送、重发冷却、手机号/实例限额、失败清理、
 * 一次性消费、尝试次数、过期、手机号规范化与账号状态变化。
 *
 * @author kewen
 * @since 2026-12-07
 */
class SmsCodePluginTest {

    private static final String CONFIG = """
            {
              "provider": "mock",
              "phoneRegion": "CN",
              "codeLength": 6,
              "resendIntervalSeconds": 60,
              "phoneResendIntervalSeconds": 60,
              "maxPerPhonePerDay": 5,
              "dailySendLimit": 50,
              "maxAttempts": 3,
              "codeTtlSeconds": 300
            }
            """;

    private static final String PER_PHONE_LIMIT_CONFIG = """
            {
              "provider": "mock",
              "resendIntervalSeconds": 0,
              "phoneResendIntervalSeconds": 0,
              "maxPerPhonePerDay": 2,
              "dailySendLimit": 50
            }
            """;

    private static final String GLOBAL_LIMIT_CONFIG = """
            {
              "provider": "mock",
              "resendIntervalSeconds": 0,
              "phoneResendIntervalSeconds": 0,
              "maxPerPhonePerDay": 100,
              "dailySendLimit": 2
            }
            """;

    private final MutableClock clock = new MutableClock(1000);
    private final FakeUserDirectory users = new FakeUserDirectory();
    private final InMemoryChallengeRepository challenges = new InMemoryChallengeRepository();
    private final CapturingSmsCodeSender sender = new CapturingSmsCodeSender();
    private final SmsCodeHasher hasher = new SmsCodeHasher();
    private final SmsCodePlugin plugin = new SmsCodePlugin(
            users, challenges, new SmsCodeGenerator(), hasher, sender,
            new PhoneNumberNormalizer(), clock);

    @Test
    void sendStoresHashedCodeAndSendsSms() {
        users.add(user("13900000003", "kewen", true, false, false));

        int resendAfterSeconds = plugin.sendCode(
                sendRequest("+86 139-0000-0003"), traceView("trace-1"));

        assertThat(resendAfterSeconds).isEqualTo(60);
        assertThat(sender.messages).hasSize(1);
        SmsCodeMessage message = sender.messages.get(0);
        assertThat(message.phone()).isEqualTo("13900000003");
        assertThat(message.code()).matches("\\d{6}");
        assertThat(message.body()).contains(message.code());

        SmsCodeChallenge challenge = challenges.findByTraceId("trace-1").orElseThrow();
        assertThat(challenge.getPhone()).isEqualTo("13900000003");
        assertThat(challenge.getCodeHash()).isNotEqualTo(message.code());
        assertThat(hasher.matches(challenge.getCodeSalt(), message.code(),
                challenge.getCodeHash())).isTrue();
        assertThat(challenge.getAttempts()).isZero();
        assertThat(challenge.getConsumedAt()).isNull();
    }

    @Test
    void sendUnknownPhoneReturnsGenericSuccessWithoutSending() {
        int resendAfterSeconds = plugin.sendCode(
                sendRequest("13900000004"), traceView("trace-1"));

        assertThat(resendAfterSeconds).isEqualTo(60);
        assertThat(sender.messages).isEmpty();
        assertThat(challenges.findByTraceId("trace-1")).isEmpty();
    }

    @Test
    void sendLockedAccountRejectedWithoutSending() {
        users.add(user("13900000003", "kewen", true, true, false));

        assertThatThrownBy(() -> plugin.sendCode(sendRequest("13900000003"), traceView("trace-1")))
                .isInstanceOf(AuthenticationPluginException.class)
                .extracting("wireCode")
                .isEqualTo("USER_IS_LOCKED");
        assertThat(sender.messages).isEmpty();
        assertThat(challenges.findByTraceId("trace-1")).isEmpty();
    }

    @Test
    void sendDisabledOrArchivedAccountRejectedWithoutSending() {
        users.add(user("13900000003", "disabled", false, false, false));
        users.add(user("13900000004", "archived", true, false, true));

        assertThatThrownBy(() -> plugin.sendCode(sendRequest("13900000003"), traceView("trace-1")))
                .extracting("wireCode")
                .isEqualTo("USER_IS_NOT_ENABLED");
        assertThatThrownBy(() -> plugin.sendCode(sendRequest("13900000004"), traceView("trace-2")))
                .extracting("wireCode")
                .isEqualTo("USER_IS_ARCHIVED");
    }

    @Test
    void sendInvalidPhoneRejectedWithoutSending() {
        assertThatThrownBy(() -> plugin.sendCode(sendRequest("12345"), traceView("trace-1")))
                .isInstanceOf(AuthenticationPluginException.class)
                .extracting("wireCode")
                .isEqualTo("INVALID_PHONE_NUMBER");
        assertThat(sender.messages).isEmpty();
    }

    @Test
    void sendWithinTraceCooldownRejected() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));

        assertThatThrownBy(() -> plugin.sendCode(sendRequest("13900000003"), traceView("trace-1")))
                .isInstanceOf(AuthenticationPluginException.class)
                .extracting("wireCode")
                .isEqualTo("VERIFICATION_CODE_RESEND_TOO_SOON");
        assertThat(sender.messages).hasSize(1);
    }

    @Test
    void sendWithinPhoneCooldownAcrossTracesRejected() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));

        assertThatThrownBy(() -> plugin.sendCode(sendRequest("13900000003"), traceView("trace-2")))
                .isInstanceOf(AuthenticationPluginException.class)
                .extracting("wireCode")
                .isEqualTo("VERIFICATION_CODE_RESEND_TOO_SOON");
        assertThat(sender.messages).hasSize(1);
    }

    @Test
    void resendAfterCooldownReplacesChallenge() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));
        clock.advanceSeconds(61);

        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));

        SmsCodeChallenge challenge = challenges.findByTraceId("trace-1").orElseThrow();
        assertThat(sender.messages).hasSize(2);
        assertThat(challenge.getAttempts()).isZero();
        assertThat(challenge.getConsumedAt()).isNull();
        assertThat(challenge.getLastSentAt()).isEqualTo(1061);
        assertThat(hasher.matches(challenge.getCodeSalt(), sender.messages.get(1).code(),
                challenge.getCodeHash())).isTrue();
    }

    @Test
    void sendCleansChallengeWhenSmsFails() {
        users.add(user("13900000003", "kewen", true, false, false));
        sender.failure = new AuthenticationPluginException(
                PluginErrorCode.SMS_SEND_FAILED, "SMS_SEND_FAILED");

        assertThatThrownBy(() -> plugin.sendCode(sendRequest("13900000003"), traceView("trace-1")))
                .isInstanceOf(AuthenticationPluginException.class)
                .extracting("wireCode")
                .isEqualTo("SMS_SEND_FAILED");
        assertThat(challenges.findByTraceId("trace-1")).isEmpty();
    }

    @Test
    void perPhoneDailyLimitRejected() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003", PER_PHONE_LIMIT_CONFIG), traceView("trace-1"));
        plugin.sendCode(sendRequest("13900000003", PER_PHONE_LIMIT_CONFIG), traceView("trace-2"));

        assertThatThrownBy(() -> plugin.sendCode(
                sendRequest("13900000003", PER_PHONE_LIMIT_CONFIG), traceView("trace-3")))
                .isInstanceOf(AuthenticationPluginException.class)
                .extracting("wireCode")
                .isEqualTo("SMS_SEND_LIMIT_EXCEEDED");
        assertThat(sender.messages).hasSize(2);
    }

    @Test
    void globalDailyLimitRejected() {
        users.add(user("13900000003", "kewen", true, false, false));
        users.add(user("13900000004", "other", true, false, false));
        plugin.sendCode(sendRequest("13900000003", GLOBAL_LIMIT_CONFIG), traceView("trace-1"));
        plugin.sendCode(sendRequest("13900000004", GLOBAL_LIMIT_CONFIG), traceView("trace-2"));

        assertThatThrownBy(() -> plugin.sendCode(
                sendRequest("13900000003", GLOBAL_LIMIT_CONFIG), traceView("trace-3")))
                .isInstanceOf(AuthenticationPluginException.class)
                .extracting("wireCode")
                .isEqualTo("SMS_SEND_LIMIT_EXCEEDED");
        assertThat(sender.messages).hasSize(2);
    }

    @Test
    void codeExpiryIsBoundedByTraceExpiry() {
        users.add(user("13900000003", "kewen", true, false, false));

        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1", 1200));

        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getExpiresAt())
                .isEqualTo(1200);
    }

    @Test
    void verifyCorrectCodeConsumesAndReturnsIdentity() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));
        String code = sender.messages.get(0).code();

        AuthResult result = plugin.verifyCode(
                verifyRequest("13900000003", code), traceView("trace-1"));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getUsername()).isEqualTo("kewen");
        assertThat(result.getUserId()).isEqualTo(1L);
        assertThat(result.getEmployeeNo()).isEqualTo("E_kewen");
        assertThat(result.getDisplayName()).isEqualTo("Kewen");
        assertThat(result.getExternalSubject()).isEqualTo("13900000003");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt())
                .isEqualTo(1000);

        AuthResult replay = plugin.verifyCode(
                verifyRequest("13900000003", code), traceView("trace-1"));
        assertThat(replay.isSuccess()).isFalse();
        assertThat(replay.getErrorCode()).isEqualTo("VERIFICATION_CODE_INVALID");
    }

    @Test
    void verifyWrongCodeIncrementsAttempts() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));
        String wrong = "000000".equals(sender.messages.get(0).code()) ? "111111" : "000000";

        AuthResult result = plugin.verifyCode(
                verifyRequest("13900000003", wrong), traceView("trace-1"));

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorCode()).isEqualTo("VERIFICATION_CODE_INVALID");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getAttempts()).isEqualTo(1);
    }

    @Test
    void verifyExpiredCodeFailsWithoutConsuming() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));
        String code = sender.messages.get(0).code();
        clock.advanceSeconds(301);

        AuthResult result = plugin.verifyCode(
                verifyRequest("13900000003", code), traceView("trace-1"));

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorCode()).isEqualTo("VERIFICATION_CODE_EXPIRED");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt()).isNull();
    }

    @Test
    void verifyTooManyAttemptsInvalidatesChallenge() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));
        String code = sender.messages.get(0).code();
        String wrong = "000000".equals(code) ? "111111" : "000000";

        plugin.verifyCode(verifyRequest("13900000003", wrong), traceView("trace-1"));
        plugin.verifyCode(verifyRequest("13900000003", wrong), traceView("trace-1"));
        AuthResult third = plugin.verifyCode(
                verifyRequest("13900000003", wrong), traceView("trace-1"));

        assertThat(third.isSuccess()).isFalse();
        assertThat(third.getErrorCode()).isEqualTo("VERIFICATION_CODE_ATTEMPTS_EXCEEDED");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt()).isNotNull();

        AuthResult afterLimit = plugin.verifyCode(
                verifyRequest("13900000003", code), traceView("trace-1"));
        assertThat(afterLimit.isSuccess()).isFalse();
        assertThat(afterLimit.getErrorCode()).isEqualTo("VERIFICATION_CODE_ATTEMPTS_EXCEEDED");
    }

    @Test
    void verifyPhoneMismatchIncrementsAttempts() {
        users.add(user("13900000003", "kewen", true, false, false));
        users.add(user("13900000004", "other", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));
        String code = sender.messages.get(0).code();

        AuthResult result = plugin.verifyCode(
                verifyRequest("13900000004", code), traceView("trace-1"));

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorCode()).isEqualTo("VERIFICATION_CODE_INVALID");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getAttempts()).isEqualTo(1);
    }

    @Test
    void verifyAccountStatusChangeFailsWithoutConsuming() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));
        String code = sender.messages.get(0).code();
        users.add(user("13900000003", "kewen", true, true, false));

        AuthResult result = plugin.verifyCode(
                verifyRequest("13900000003", code), traceView("trace-1"));

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorCode()).isEqualTo("USER_IS_LOCKED");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt()).isNull();
    }

    @Test
    void verifyMalformedCodeFailsWithoutIncrementingAttempts() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));

        AuthResult result = plugin.verifyCode(
                verifyRequest("13900000003", "abc"), traceView("trace-1"));

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorCode()).isEqualTo("VERIFICATION_CODE_INVALID");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getAttempts()).isZero();
    }

    @Test
    void verifyInvalidPhoneReturnsInvalidPhoneNumber() {
        AuthResult result = plugin.verifyCode(
                verifyRequest("12345", "123456"), traceView("trace-1"));

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorCode()).isEqualTo("INVALID_PHONE_NUMBER");
    }

    @Test
    void verifyMissingChallengeReturnsInvalidCode() {
        users.add(user("13900000003", "kewen", true, false, false));

        AuthResult result = plugin.verifyCode(
                verifyRequest("13900000003", "123456"), traceView("trace-1"));

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorCode()).isEqualTo("VERIFICATION_CODE_INVALID");
    }

    private VerificationCodeRequest sendRequest(String phone) {
        return sendRequest(phone, CONFIG);
    }

    private VerificationCodeRequest sendRequest(String phone, String config) {
        return new VerificationCodeRequest(instanceView(config), phone, null);
    }

    private VerificationCodeRequest verifyRequest(String phone, String code) {
        return new VerificationCodeRequest(instanceView(CONFIG), phone, code);
    }

    private AuthenticationPluginInstanceView instanceView(String config) {
        return new AuthenticationPluginInstanceView("sms-code", "system_plugin_sms_code",
                "SMS Login", config);
    }

    private AuthTraceView traceView(String traceId) {
        return traceView(traceId, 4600);
    }

    private AuthTraceView traceView(String traceId, long expiresAt) {
        return new AuthTraceView(traceId, "login-1", "sms-code", "auth_uuid_sms_code",
                null, 1000, expiresAt);
    }

    private UserView user(String phone, String username,
                                 boolean enabled, boolean locked, boolean archived) {
        return new UserView(1L, "E_" + username, username,
                username.substring(0, 1).toUpperCase() + username.substring(1),
                username + "@example.com", phone, enabled, locked, archived);
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(long epochSecond) {
            this.instant = Instant.ofEpochSecond(epochSecond);
        }

        private void advanceSeconds(long seconds) {
            this.instant = instant.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    private static final class FakeUserDirectory implements UserDirectory {

        private final Map<String, UserView> users = new HashMap<>();

        private void add(UserView user) {
            users.put(user.getPhone(), user);
        }

        @Override
        public Optional<UserView> findByUsername(String username) {
            return users.values().stream()
                    .filter(user -> user.getUsername().equals(username))
                    .findFirst();
        }

        @Override
        public Optional<UserView> findById(long id) {
            return users.values().stream()
                    .filter(user -> user.getId() == id)
                    .findFirst();
        }

        @Override
        public Optional<UserView> findByEmployeeNo(String employeeNo) {
            return users.values().stream()
                    .filter(user -> user.getEmployeeNo().equals(employeeNo))
                    .findFirst();
        }

        @Override
        public Optional<UserView> findByEmail(String email) {
            return users.values().stream()
                    .filter(user -> email != null && email.equals(user.getEmail()))
                    .findFirst();
        }

        @Override
        public Optional<UserView> findByPhone(String phone) {
            return Optional.ofNullable(users.get(phone));
        }
    }

    private static final class CapturingSmsCodeSender implements SmsCodeSender {

        private final List<SmsCodeMessage> messages = new ArrayList<>();
        private RuntimeException failure;

        @Override
        public void send(SmsCodePluginConfig config, SmsCodeMessage message) {
            if (failure != null) {
                throw failure;
            }
            messages.add(message);
        }
    }

    private static final class InMemoryChallengeRepository implements SmsCodeChallengeRepository {

        private final Map<String, SmsCodeChallenge> challenges = new HashMap<>();
        private final List<SendRecord> sends = new ArrayList<>();

        @Override
        public void initializeSchema() {
        }

        @Override
        public void saveOrReplace(SmsCodeChallenge challenge) {
            challenges.put(challenge.getTraceId(), challenge);
            sends.add(new SendRecord(challenge.getAuthenticationPluginInstanceId(),
                    challenge.getTraceId(), challenge.getPhone(), challenge.getLastSentAt()));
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
            sends.removeIf(record -> record.traceId().equals(traceId));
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
        public long countByPhoneSince(String instanceId, String phone, long since) {
            return sends.stream()
                    .filter(record -> instanceId.equals(record.instanceId())
                            && phone.equals(record.phone()) && record.sentAt() >= since)
                    .count();
        }

        @Override
        public long countSince(String instanceId, long since) {
            return sends.stream()
                    .filter(record -> instanceId.equals(record.instanceId())
                            && record.sentAt() >= since)
                    .count();
        }

        private record SendRecord(String instanceId, String traceId, String phone, long sentAt) {
        }
    }
}
