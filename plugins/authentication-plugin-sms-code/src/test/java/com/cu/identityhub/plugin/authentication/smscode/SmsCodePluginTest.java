package com.cu.identityhub.plugin.authentication.smscode;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthTraceView;
import com.cu.identityhub.plugin.authentication.core.model.SendVerificationCodeRequest;
import com.cu.identityhub.plugin.authentication.core.model.VerifyVerificationCodeRequest;
import com.cu.identityhub.plugin.authentication.core.model.LocalAccountView;
import com.cu.identityhub.plugin.authentication.core.host.LocalAccountLookup;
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

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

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
    private final FakeLocalAccountLookup users = new FakeLocalAccountLookup();
    private final InMemoryChallengeStore challenges = new InMemoryChallengeStore();
    private final CapturingSmsCodeSender sender = new CapturingSmsCodeSender();
    private final SmsCodeHasher hasher = new SmsCodeHasher();
    /** 失败上报替身：验证码未认证失败不得触达账号锁定计数。 */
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

        assertAuthFailure(() -> plugin.sendCode(sendRequest("13900000003"), traceView("trace-1")),
                "USER_IS_LOCKED");
        assertThat(sender.messages).isEmpty();
        assertThat(challenges.findByTraceId("trace-1")).isEmpty();
    }

    @Test
    void sendDisabledOrArchivedAccountRejectedWithoutSending() {
        users.add(user("13900000003", "disabled", false, false, false));
        users.add(user("13900000004", "archived", true, false, true));

        assertAuthFailure(() -> plugin.sendCode(sendRequest("13900000003"), traceView("trace-1")),
                "USER_IS_NOT_ENABLED");
        assertAuthFailure(() -> plugin.sendCode(sendRequest("13900000004"), traceView("trace-2")),
                "USER_IS_ARCHIVED");
    }

    @Test
    void sendInvalidPhoneRejectedWithoutSending() {
        assertAuthFailure(() -> plugin.sendCode(sendRequest("12345"), traceView("trace-1")),
                "INVALID_PHONE_NUMBER");
        assertThat(sender.messages).isEmpty();
    }

    @Test
    void sendWithinTraceCooldownRejected() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));

        assertAuthFailure(() -> plugin.sendCode(sendRequest("13900000003"), traceView("trace-1")),
                "VERIFICATION_CODE_RESEND_TOO_SOON");
        assertThat(sender.messages).hasSize(1);
    }

    @Test
    void sendWithinPhoneCooldownAcrossTracesRejected() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));

        assertAuthFailure(() -> plugin.sendCode(sendRequest("13900000003"), traceView("trace-2")),
                "VERIFICATION_CODE_RESEND_TOO_SOON");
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
        sender.failure = AuthenticationException.channelFailure(AuthenticationPluginErrors.SMS_SEND_FAILED);

        assertAuthFailure(() -> plugin.sendCode(sendRequest("13900000003"), traceView("trace-1")),
                "SMS_SEND_FAILED");
        assertThat(challenges.findByTraceId("trace-1")).isEmpty();
    }

    @Test
    void perPhoneDailyLimitRejected() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003", PER_PHONE_LIMIT_CONFIG), traceView("trace-1"));
        plugin.sendCode(sendRequest("13900000003", PER_PHONE_LIMIT_CONFIG), traceView("trace-2"));

        assertAuthFailure(() -> plugin.sendCode(
                sendRequest("13900000003", PER_PHONE_LIMIT_CONFIG), traceView("trace-3")),
                "SMS_SEND_LIMIT_EXCEEDED");
        assertThat(sender.messages).hasSize(2);
    }

    @Test
    void globalDailyLimitRejected() {
        users.add(user("13900000003", "kewen", true, false, false));
        users.add(user("13900000004", "other", true, false, false));
        plugin.sendCode(sendRequest("13900000003", GLOBAL_LIMIT_CONFIG), traceView("trace-1"));
        plugin.sendCode(sendRequest("13900000004", GLOBAL_LIMIT_CONFIG), traceView("trace-2"));

        assertAuthFailure(() -> plugin.sendCode(
                sendRequest("13900000003", GLOBAL_LIMIT_CONFIG), traceView("trace-3")),
                "SMS_SEND_LIMIT_EXCEEDED");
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

        assertThat(result.principal().username()).isEqualTo("kewen");
        assertThat(result.principal().userId()).isEqualTo(1L);
        assertThat(result.principal().employeeNo()).isEqualTo("E_kewen");
        assertThat(result.principal().displayName()).isEqualTo("Kewen");
        assertThat(result.externalSubject()).isEqualTo("13900000003");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt())
                .isEqualTo(1000);

        assertAuthFailure(() -> plugin.verifyCode(
                verifyRequest("13900000003", code), traceView("trace-1")),
                "VERIFICATION_CODE_INVALID");
    }

    @Test
    void verifyWrongCodeIncrementsAttempts() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));
        String wrong = "000000".equals(sender.messages.get(0).code()) ? "111111" : "000000";

        assertAuthFailure(() -> plugin.verifyCode(
                verifyRequest("13900000003", wrong), traceView("trace-1")),
                "VERIFICATION_CODE_INVALID");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getAttempts()).isEqualTo(1);
        assertThat(challenges.failureCountByPhone("13900000003")).isEqualTo(1);
    }

    @Test
    void verifyExpiredCodeFailsWithoutConsuming() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));
        String code = sender.messages.get(0).code();
        clock.advanceSeconds(301);

        assertAuthFailure(() -> plugin.verifyCode(
                verifyRequest("13900000003", code), traceView("trace-1")),
                "VERIFICATION_CODE_EXPIRED");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt()).isNull();
    }

    @Test
    void verifyTemporarilyLockedAccountFailsWithoutConsuming() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));
        String code = sender.messages.get(0).code();
        users.add(user("13900000003", "kewen", true, false, false, true));

        assertAuthFailure(() -> plugin.verifyCode(
                verifyRequest("13900000003", code), traceView("trace-1")),
                "USER_IS_LOCKED");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt()).isNull();
    }

    @Test
    void verifyTooManyAttemptsInvalidatesChallenge() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));
        String code = sender.messages.get(0).code();
        String wrong = "000000".equals(code) ? "111111" : "000000";

        assertAuthFailure(() -> plugin.verifyCode(verifyRequest("13900000003", wrong), traceView("trace-1")),
                "VERIFICATION_CODE_INVALID");
        assertAuthFailure(() -> plugin.verifyCode(verifyRequest("13900000003", wrong), traceView("trace-1")),
                "VERIFICATION_CODE_INVALID");
        assertAuthFailure(() -> plugin.verifyCode(verifyRequest("13900000003", wrong), traceView("trace-1")),
                "VERIFICATION_CODE_ATTEMPTS_EXCEEDED");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt()).isNotNull();

        assertAuthFailure(() -> plugin.verifyCode(verifyRequest("13900000003", code), traceView("trace-1")),
                "VERIFICATION_CODE_ATTEMPTS_EXCEEDED");
    }

    @Test
    void verifyPhoneMismatchIncrementsAttempts() {
        users.add(user("13900000003", "kewen", true, false, false));
        users.add(user("13900000004", "other", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));
        String code = sender.messages.get(0).code();

        assertAuthFailure(() -> plugin.verifyCode(
                verifyRequest("13900000004", code), traceView("trace-1")),
                "VERIFICATION_CODE_INVALID");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getAttempts()).isEqualTo(1);
        // 目的地不符只计挑战固化号码的窗口，不得拿提交值污染他人窗口，更不得上报锁定计数。
        assertThat(challenges.failureCountByPhone("13900000003")).isEqualTo(1);
        assertThat(challenges.failureCountByPhone("13900000004")).isZero();
    }

    @Test
    void destinationFailureWindowAtThresholdRejectsGenericInvalidWithoutConsuming() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));
        String wrong = wrongCode(sender.messages.get(0).code());

        assertAuthFailure(() -> plugin.verifyCode(
                verifyRequest("13900000003", wrong), traceView("trace-1")),
                "VERIFICATION_CODE_INVALID");
        assertAuthFailure(() -> plugin.verifyCode(
                verifyRequest("13900000003", wrong), traceView("trace-1")),
                "VERIFICATION_CODE_INVALID");
        assertAuthFailure(() -> plugin.verifyCode(
                verifyRequest("13900000003", wrong), traceView("trace-1")),
                "VERIFICATION_CODE_ATTEMPTS_EXCEEDED");
        assertThat(challenges.failureCountByPhone("13900000003")).isEqualTo(3);

        // 新挑战虽未达轨迹尝试上限，目的地窗口已达阈值：正确码也按普通无效码泛化拒绝且不消耗挑战。
        clock.advanceSeconds(61);
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));
        String freshCode = sender.messages.get(1).code();

        assertAuthFailure(() -> plugin.verifyCode(
                verifyRequest("13900000003", freshCode), traceView("trace-1")),
                "VERIFICATION_CODE_INVALID");
        SmsCodeChallenge fresh = challenges.findByTraceId("trace-1").orElseThrow();
        assertThat(fresh.getConsumedAt()).isNull();
        assertThat(fresh.getAttempts()).isZero();
    }

    @Test
    void successfulVerifyClearsDestinationFailureWindow() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));
        String code = sender.messages.get(0).code();
        String wrong = wrongCode(code);

        assertAuthFailure(() -> plugin.verifyCode(
                verifyRequest("13900000003", wrong), traceView("trace-1")),
                "VERIFICATION_CODE_INVALID");
        assertThat(challenges.failureCountByPhone("13900000003")).isEqualTo(1);

        plugin.verifyCode(verifyRequest("13900000003", code), traceView("trace-1"));

        assertThat(challenges.failureCountByPhone("13900000003")).isZero();
    }

    @Test
    void verifyAccountStatusChangeFailsWithoutConsuming() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));
        String code = sender.messages.get(0).code();
        users.add(user("13900000003", "kewen", true, true, false));

        assertAuthFailure(() -> plugin.verifyCode(
                verifyRequest("13900000003", code), traceView("trace-1")),
                "USER_IS_LOCKED");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt()).isNull();
    }

    @Test
    void verifyMalformedCodeFailsWithoutIncrementingAttempts() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest("13900000003"), traceView("trace-1"));

        assertAuthFailure(() -> plugin.verifyCode(
                verifyRequest("13900000003", "abc"), traceView("trace-1")),
                "VERIFICATION_CODE_INVALID");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getAttempts()).isZero();
    }

    @Test
    void verifyInvalidPhoneReturnsInvalidPhoneNumber() {
        assertAuthFailure(() -> plugin.verifyCode(
                verifyRequest("12345", "123456"), traceView("trace-1")),
                "INVALID_PHONE_NUMBER");
    }

    @Test
    void verifyMissingChallengeReturnsInvalidCode() {
        users.add(user("13900000003", "kewen", true, false, false));

        assertAuthFailure(() -> plugin.verifyCode(
                verifyRequest("13900000003", "123456"), traceView("trace-1")),
                "VERIFICATION_CODE_INVALID");
    }

    @Test
    void declaresFirstAndSecondStepSupport() {
        assertThat(plugin.supportFirstAuth()).isTrue();
        assertThat(plugin.supportSecondAuth()).isTrue();
    }

    @Test
    void secondStepSendDeliversToBoundPhoneWithoutDestinationInput() {
        users.add(user("13900000003", "kewen", true, false, false));

        int resendAfterSeconds = plugin.sendCode(
                sendRequest(null), secondTraceView("trace-1", 1L));

        assertThat(resendAfterSeconds).isEqualTo(60);
        assertThat(sender.messages).hasSize(1);
        assertThat(sender.messages.get(0).phone()).isEqualTo("13900000003");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getPhone())
                .isEqualTo("13900000003");
    }

    @Test
    void secondStepSendIgnoresClientSuppliedDestination() {
        users.add(userWithId(1L, "13900000003", "kewen", true, false, false));
        users.add(userWithId(2L, "13900000004", "other", true, false, false));

        plugin.sendCode(sendRequest("13900000004"), secondTraceView("trace-1", 1L));

        // 客户端传入的是他人号码：第二步仍只能发到预期账号的绑定号码，防验证码被重定向。
        assertThat(sender.messages).hasSize(1);
        assertThat(sender.messages.get(0).phone()).isEqualTo("13900000003");
    }

    @Test
    void secondStepSendWithoutBoundPhoneFailsExplicitly() {
        users.add(userWithId(1L, null, "kewen", true, false, false));

        assertAuthFailure(() -> plugin.sendCode(
                sendRequest(null), secondTraceView("trace-1", 1L)),
                "DESTINATION_NOT_BOUND");
        assertThat(sender.messages).isEmpty();
        assertThat(challenges.findByTraceId("trace-1")).isEmpty();

        // 预期账号不存在同样显式失败，不能沿用第一步的静默成功让用户空等。
        assertAuthFailure(() -> plugin.sendCode(
                sendRequest(null), secondTraceView("trace-2", 999L)),
                "DESTINATION_NOT_BOUND");
    }

    @Test
    void secondStepSendToLockedBoundAccountRejected() {
        users.add(user("13900000003", "kewen", true, true, false));

        assertAuthFailure(() -> plugin.sendCode(
                sendRequest(null), secondTraceView("trace-1", 1L)),
                "USER_IS_LOCKED");
        assertThat(sender.messages).isEmpty();
    }

    @Test
    void secondStepVerifySucceedsWithCodeOnly() {
        users.add(user("13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest(null), secondTraceView("trace-1", 1L));
        String code = sender.messages.get(0).code();

        AuthResult result = plugin.verifyCode(
                verifyRequest(null, code), secondTraceView("trace-1", 1L));

        assertThat(result.principal().username()).isEqualTo("kewen");
        assertThat(result.principal().userId()).isEqualTo(1L);
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt())
                .isEqualTo(1000);
    }

    @Test
    void secondStepVerifyRejectsWhenBoundPhoneResolvesToAnotherUser() {
        users.add(userWithId(1L, "13900000003", "kewen", true, false, false));
        plugin.sendCode(sendRequest(null), secondTraceView("trace-1", 1L));
        String code = sender.messages.get(0).code();
        // 发码后绑定号码被转给另一账号，解出身份与预期不符时不能把第二步记到错误用户头上。
        users.add(userWithId(2L, "13900000003", "other", true, false, false));

        assertAuthFailure(() -> plugin.verifyCode(
                verifyRequest(null, code), secondTraceView("trace-1", 1L)),
                "VERIFICATION_CODE_INVALID");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt()).isNull();
    }

    private String wrongCode(String code) {
        return "000000".equals(code) ? "111111" : "000000";
    }

    private void assertAuthFailure(ThrowingCallable executable, String expectedCode) {
        assertThatThrownBy(executable)
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo(expectedCode));
    }

    private SendVerificationCodeRequest sendRequest(String phone) {
        return sendRequest(phone, CONFIG);
    }

    private SendVerificationCodeRequest sendRequest(String phone, String config) {
        return new SendVerificationCodeRequest(instanceView(config), phone);
    }

    private VerifyVerificationCodeRequest verifyRequest(String phone, String code) {
        return new VerifyVerificationCodeRequest(instanceView(CONFIG), phone, code);
    }

    private AuthenticationPluginInstanceView instanceView(String config) {
        return new AuthenticationPluginInstanceView("sms-code", SmsCodePlugin.SYSTEM_PLUGIN_SMS_CODE,
                "SMS Login", config);
    }

    private AuthTraceView traceView(String traceId) {
        return traceView(traceId, 4600);
    }

    private AuthTraceView traceView(String traceId, long expiresAt) {
        return new AuthTraceView(traceId, "login-1", "sms-code",
                null, 1000, expiresAt);
    }

    private AuthTraceView secondTraceView(String traceId, Long expectedUserId) {
        return new AuthTraceView(traceId, "login-1", "sms-code",
                null, 1000, 4600, expectedUserId);
    }

    private LocalAccountView userWithId(long userId, String phone, String username,
                                        boolean enabled, boolean locked, boolean archived) {
        return new LocalAccountView(userId, "E_" + username, username,
                username.substring(0, 1).toUpperCase() + username.substring(1),
                username + "@example.com", phone, enabled, locked, archived, false);
    }

    private LocalAccountView user(String phone, String username,
                                 boolean enabled, boolean locked, boolean archived) {
        return user(phone, username, enabled, locked, archived, false);
    }

    private LocalAccountView user(String phone, String username,
                                 boolean enabled, boolean locked, boolean archived, boolean temporarilyLocked) {
        return new LocalAccountView(1L, "E_" + username, username,
                username.substring(0, 1).toUpperCase() + username.substring(1),
                username + "@example.com", phone, enabled, locked, archived, temporarilyLocked);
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

    private static final class FakeLocalAccountLookup implements LocalAccountLookup {

        private final Map<String, LocalAccountView> users = new HashMap<>();

        private void add(LocalAccountView user) {
            users.put(user.phone(), user);
        }

        @Override
        public Optional<LocalAccountView> findByUsername(String username) {
            return users.values().stream().filter(user -> user.username().equals(username)).findFirst();
        }

        @Override
        public Optional<LocalAccountView> findByEmail(String email) {
            return users.values().stream()
                    .filter(user -> email != null && email.equals(user.email()))
                    .findFirst();
        }

        @Override
        public Optional<LocalAccountView> findByPhone(String phone) {
            return users.values().stream()
                    .filter(user -> phone != null && phone.equals(user.phone()))
                    .findFirst();
        }

        @Override
        public Optional<LocalAccountView> findById(long userId) {
            return users.values().stream()
                    .filter(user -> user.userId() == userId)
                    .findFirst();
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

    private static final class InMemoryChallengeStore implements SmsCodeChallengeStore {

        private final Map<String, SmsCodeChallenge> challenges = new HashMap<>();
        private final List<SendRecord> sends = new ArrayList<>();
        /** 按手机号记录的窗口失败计数替身（真实键材料由缓存 Store 测试覆盖）。 */
        private final Map<String, Long> failuresByPhone = new HashMap<>();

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

        @Override
        public void recordSend(String instanceId, String phone, long now) {
            sends.add(new SendRecord(instanceId, null, phone, now));
        }

        @Override
        public long failureCountByPhone(String phone) {
            return failuresByPhone.getOrDefault(phone, 0L);
        }

        @Override
        public long incrementFailuresByPhone(String phone, long now) {
            long updated = failureCountByPhone(phone) + 1;
            failuresByPhone.put(phone, updated);
            return updated;
        }

        @Override
        public void clearFailuresByPhone(String phone) {
            failuresByPhone.remove(phone);
        }

        private record SendRecord(String instanceId, String traceId, String phone, long sentAt) {
        }
    }
}
