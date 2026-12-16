package com.cu.identityhub.plugin.authentication.emailcode;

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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 验证邮箱验证码插件的发送、重发冷却、失败清理、一次性消费、
 * 尝试次数、过期与账号状态变化。
 *
 * @author kewen
 * @since 2026-12-07
 */
class EmailCodePluginTest {

    private static final String CONFIG = """
            {
              "smtpHost": "localhost",
              "smtpPort": 1025,
              "smtpStarttls": false,
              "fromAddress": "noreply@example.com",
              "resendIntervalSeconds": 60,
              "maxAttempts": 3,
              "codeTtlSeconds": 300
            }
            """;

    private static final Pattern CODE_PATTERN = Pattern.compile("\\b(\\d{6})\\b");

    private final MutableClock clock = new MutableClock(1000);
    private final FakeLocalAccountLookup users = new FakeLocalAccountLookup();
    private final InMemoryChallengeStore challenges = new InMemoryChallengeStore();
    private final CapturingEmailCodeSender sender = new CapturingEmailCodeSender();
    private final EmailCodeHasher hasher = new EmailCodeHasher();
    /** 失败上报替身：验证码未认证失败不得触达账号锁定计数。 */
    private final EmailCodePlugin plugin = new EmailCodePlugin(
            users, challenges, new EmailCodeGenerator(), hasher, sender, clock);

    @Test
    void sendStoresHashedCodeAndSendsEmail() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));

        int resendAfterSeconds = plugin.sendCode(sendRequest("User@Example.com"), traceView());

        assertThat(resendAfterSeconds).isEqualTo(60);
        assertThat(sender.messages).hasSize(1);
        EmailCodeMessage message = sender.messages.get(0);
        assertThat(message.to()).isEqualTo("user@example.com");

        String code = extractCode(message.body());
        EmailCodeChallenge challenge = challenges.findByTraceId("trace-1").orElseThrow();
        assertThat(challenge.getEmail()).isEqualTo("user@example.com");
        assertThat(challenge.getCodeHash()).isNotEqualTo(code);
        assertThat(hasher.matches(challenge.getCodeSalt(), code, challenge.getCodeHash())).isTrue();
        assertThat(challenge.getAttempts()).isZero();
        assertThat(challenge.getConsumedAt()).isNull();
    }

    @Test
    void sendUnknownEmailReturnsGenericSuccessWithoutSending() {
        int resendAfterSeconds = plugin.sendCode(sendRequest("missing@example.com"), traceView());

        assertThat(resendAfterSeconds).isEqualTo(60);
        assertThat(sender.messages).isEmpty();
        assertThat(challenges.findByTraceId("trace-1")).isEmpty();
    }

    @Test
    void sendLockedAccountRejectedWithoutSending() {
        users.add(user("user@example.com", "admin", "Administrator", true, true, false));

        assertAuthFailure(() -> plugin.sendCode(sendRequest("user@example.com"), traceView()),
                "USER_IS_LOCKED");
        assertThat(sender.messages).isEmpty();
        assertThat(challenges.findByTraceId("trace-1")).isEmpty();
    }

    @Test
    void sendWithinCooldownRejected() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        plugin.sendCode(sendRequest("user@example.com"), traceView());

        assertAuthFailure(() -> plugin.sendCode(sendRequest("user@example.com"), traceView()),
                "VERIFICATION_CODE_RESEND_TOO_SOON");
        assertThat(sender.messages).hasSize(1);
    }

    @Test
    void resendAfterCooldownReplacesChallenge() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        plugin.sendCode(sendRequest("user@example.com"), traceView());
        clock.advanceSeconds(61);

        plugin.sendCode(sendRequest("user@example.com"), traceView());

        String latestCode = extractCode(sender.messages.get(1).body());
        EmailCodeChallenge challenge = challenges.findByTraceId("trace-1").orElseThrow();
        assertThat(sender.messages).hasSize(2);
        assertThat(challenge.getAttempts()).isZero();
        assertThat(challenge.getConsumedAt()).isNull();
        assertThat(challenge.getLastSentAt()).isEqualTo(1061);
        assertThat(hasher.matches(challenge.getCodeSalt(), latestCode, challenge.getCodeHash())).isTrue();
    }

    @Test
    void sendCleansChallengeWhenMailFails() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        sender.failure = AuthenticationException.channelFailure(AuthenticationPluginErrors.EMAIL_SEND_FAILED);

        assertAuthFailure(() -> plugin.sendCode(sendRequest("user@example.com"), traceView()),
                "EMAIL_SEND_FAILED");
        assertThat(challenges.findByTraceId("trace-1")).isEmpty();
    }

    @Test
    void verifyCorrectCodeConsumesAndReturnsIdentity() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        plugin.sendCode(sendRequest("user@example.com"), traceView());
        String code = extractCode(sender.messages.get(0).body());

        AuthResult result = plugin.verifyCode(verifyRequest("user@example.com", code), traceView());

        assertThat(result.principal().username()).isEqualTo("admin");
        assertThat(result.principal().userId()).isEqualTo(1L);
        assertThat(result.principal().employeeNo()).isEqualTo("E_admin");
        assertThat(result.principal().displayName()).isEqualTo("Administrator");
        assertThat(result.externalSubject()).isEqualTo("user@example.com");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt()).isEqualTo(1000);

        assertAuthFailure(() -> plugin.verifyCode(verifyRequest("user@example.com", code), traceView()),
                "VERIFICATION_CODE_INVALID");
    }

    @Test
    void verifyWrongCodeIncrementsAttempts() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        plugin.sendCode(sendRequest("user@example.com"), traceView());
        String code = extractCode(sender.messages.get(0).body());
        String wrong = "000000".equals(code) ? "111111" : "000000";

        assertAuthFailure(() -> plugin.verifyCode(verifyRequest("user@example.com", wrong), traceView()),
                "VERIFICATION_CODE_INVALID");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getAttempts()).isEqualTo(1);
        assertThat(challenges.failureCountByEmail("user@example.com")).isEqualTo(1);
    }

    @Test
    void verifyExpiredCodeFailsWithoutConsuming() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        plugin.sendCode(sendRequest("user@example.com"), traceView());
        String code = extractCode(sender.messages.get(0).body());
        clock.advanceSeconds(301);

        assertAuthFailure(() -> plugin.verifyCode(verifyRequest("user@example.com", code), traceView()),
                "VERIFICATION_CODE_EXPIRED");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt()).isNull();
    }

    @Test
    void verifyTemporarilyLockedAccountFailsWithoutConsuming() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        plugin.sendCode(sendRequest("user@example.com"), traceView());
        String code = extractCode(sender.messages.get(0).body());
        users.add(user("user@example.com", "admin", "Administrator", true, false, false, true));

        assertAuthFailure(() -> plugin.verifyCode(verifyRequest("user@example.com", code), traceView()),
                "USER_IS_LOCKED");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt()).isNull();
    }

    @Test
    void verifyTooManyAttemptsInvalidatesChallenge() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        plugin.sendCode(sendRequest("user@example.com"), traceView());
        String code = extractCode(sender.messages.get(0).body());
        String wrong = "000000".equals(code) ? "111111" : "000000";

        assertAuthFailure(() -> plugin.verifyCode(verifyRequest("user@example.com", wrong), traceView()),
                "VERIFICATION_CODE_INVALID");
        assertAuthFailure(() -> plugin.verifyCode(verifyRequest("user@example.com", wrong), traceView()),
                "VERIFICATION_CODE_INVALID");
        assertAuthFailure(() -> plugin.verifyCode(verifyRequest("user@example.com", wrong), traceView()),
                "VERIFICATION_CODE_ATTEMPTS_EXCEEDED");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt()).isNotNull();

        assertAuthFailure(() -> plugin.verifyCode(verifyRequest("user@example.com", code), traceView()),
                "VERIFICATION_CODE_ATTEMPTS_EXCEEDED");
    }

    @Test
    void verifyEmailMismatchIncrementsAttempts() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        users.add(user("other@example.com", "other", "Other", true, false, false));
        plugin.sendCode(sendRequest("user@example.com"), traceView());
        String code = extractCode(sender.messages.get(0).body());

        assertAuthFailure(() -> plugin.verifyCode(verifyRequest("other@example.com", code), traceView()),
                "VERIFICATION_CODE_INVALID");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getAttempts()).isEqualTo(1);
        // 目的地不符只计挑战固化邮箱的窗口，不得拿提交值污染他人窗口，更不得上报锁定计数。
        assertThat(challenges.failureCountByEmail("user@example.com")).isEqualTo(1);
        assertThat(challenges.failureCountByEmail("other@example.com")).isZero();
    }

    @Test
    void destinationFailureWindowAtThresholdRejectsGenericInvalidWithoutConsuming() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        plugin.sendCode(sendRequest("user@example.com"), traceView());
        String wrong = wrongCode(extractCode(sender.messages.get(0).body()));

        assertAuthFailure(() -> plugin.verifyCode(verifyRequest("user@example.com", wrong), traceView()),
                "VERIFICATION_CODE_INVALID");
        assertAuthFailure(() -> plugin.verifyCode(verifyRequest("user@example.com", wrong), traceView()),
                "VERIFICATION_CODE_INVALID");
        assertAuthFailure(() -> plugin.verifyCode(verifyRequest("user@example.com", wrong), traceView()),
                "VERIFICATION_CODE_ATTEMPTS_EXCEEDED");
        assertThat(challenges.failureCountByEmail("user@example.com")).isEqualTo(3);

        // 新挑战虽未达轨迹尝试上限，目的地窗口已达阈值：正确码也按普通无效码泛化拒绝且不消耗挑战。
        clock.advanceSeconds(61);
        plugin.sendCode(sendRequest("user@example.com"), traceView());
        String freshCode = extractCode(sender.messages.get(1).body());

        assertAuthFailure(() -> plugin.verifyCode(verifyRequest("user@example.com", freshCode), traceView()),
                "VERIFICATION_CODE_INVALID");
        EmailCodeChallenge fresh = challenges.findByTraceId("trace-1").orElseThrow();
        assertThat(fresh.getConsumedAt()).isNull();
        assertThat(fresh.getAttempts()).isZero();
    }

    @Test
    void successfulVerifyClearsDestinationFailureWindow() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        plugin.sendCode(sendRequest("user@example.com"), traceView());
        String code = extractCode(sender.messages.get(0).body());
        String wrong = wrongCode(code);

        assertAuthFailure(() -> plugin.verifyCode(verifyRequest("user@example.com", wrong), traceView()),
                "VERIFICATION_CODE_INVALID");
        assertThat(challenges.failureCountByEmail("user@example.com")).isEqualTo(1);

        plugin.verifyCode(verifyRequest("user@example.com", code), traceView());

        assertThat(challenges.failureCountByEmail("user@example.com")).isZero();
    }

    @Test
    void verifyAccountStatusChangeFailsWithoutConsuming() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        plugin.sendCode(sendRequest("user@example.com"), traceView());
        String code = extractCode(sender.messages.get(0).body());
        users.add(user("user@example.com", "admin", "Administrator", true, true, false));

        assertAuthFailure(() -> plugin.verifyCode(verifyRequest("user@example.com", code), traceView()),
                "USER_IS_LOCKED");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt()).isNull();
    }

    @Test
    void verifyMalformedCodeFailsWithoutIncrementingAttempts() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        plugin.sendCode(sendRequest("user@example.com"), traceView());

        assertAuthFailure(() -> plugin.verifyCode(verifyRequest("user@example.com", "abc"), traceView()),
                "VERIFICATION_CODE_INVALID");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getAttempts()).isZero();
    }

    @Test
    void declaresFirstAndSecondStepSupport() {
        assertThat(plugin.supportFirstAuth()).isTrue();
        assertThat(plugin.supportSecondAuth()).isTrue();
    }

    @Test
    void secondStepSendDeliversToBoundEmailWithoutDestinationInput() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));

        int resendAfterSeconds = plugin.sendCode(sendRequest(null), secondTraceView(1L));

        assertThat(resendAfterSeconds).isEqualTo(60);
        assertThat(sender.messages).hasSize(1);
        assertThat(sender.messages.get(0).to()).isEqualTo("user@example.com");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getEmail())
                .isEqualTo("user@example.com");
    }

    @Test
    void secondStepSendIgnoresClientSuppliedDestination() {
        users.add(userWithId(1L, "user@example.com", "admin", "Administrator", true, false, false));
        users.add(userWithId(2L, "other@example.com", "other", "Other", true, false, false));

        plugin.sendCode(sendRequest("other@example.com"), secondTraceView(1L));

        // 客户端传入的是他人邮箱：第二步仍只能发到预期账号的绑定邮箱，防验证码被重定向。
        assertThat(sender.messages).hasSize(1);
        assertThat(sender.messages.get(0).to()).isEqualTo("user@example.com");
    }

    @Test
    void secondStepSendWithoutBoundEmailFailsExplicitly() {
        users.add(userWithId(1L, null, "admin", "Administrator", true, false, false));

        assertAuthFailure(() -> plugin.sendCode(sendRequest(null), secondTraceView(1L)),
                "DESTINATION_NOT_BOUND");
        assertThat(sender.messages).isEmpty();
        assertThat(challenges.findByTraceId("trace-1")).isEmpty();

        // 预期账号不存在同样显式失败，不能沿用第一步的静默成功让用户空等。
        assertAuthFailure(() -> plugin.sendCode(sendRequest(null), secondTraceView(999L)),
                "DESTINATION_NOT_BOUND");
    }

    @Test
    void secondStepVerifySucceedsWithCodeOnly() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        plugin.sendCode(sendRequest(null), secondTraceView(1L));
        String code = extractCode(sender.messages.get(0).body());

        AuthResult result = plugin.verifyCode(verifyRequest(null, code), secondTraceView(1L));

        assertThat(result.principal().username()).isEqualTo("admin");
        assertThat(result.principal().userId()).isEqualTo(1L);
        assertThat(result.externalSubject()).isEqualTo("user@example.com");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt()).isEqualTo(1000);
    }

    @Test
    void secondStepVerifyRejectsWhenBoundEmailResolvesToAnotherUser() {
        users.add(userWithId(1L, "user@example.com", "admin", "Administrator", true, false, false));
        plugin.sendCode(sendRequest(null), secondTraceView(1L));
        String code = extractCode(sender.messages.get(0).body());
        // 发码后绑定邮箱被转给另一账号，解出身份与预期不符时不能把第二步记到错误用户头上。
        users.add(userWithId(2L, "user@example.com", "other", "Other", true, false, false));

        assertAuthFailure(() -> plugin.verifyCode(verifyRequest(null, code), secondTraceView(1L)),
                "VERIFICATION_CODE_INVALID");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt()).isNull();
    }

    private void assertAuthFailure(ThrowingCallable executable, String expectedCode) {
        assertThatThrownBy(executable)
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo(expectedCode));
    }

    private SendVerificationCodeRequest sendRequest(String email) {
        return new SendVerificationCodeRequest(instanceView(), email);
    }

    private VerifyVerificationCodeRequest verifyRequest(String email, String code) {
        return new VerifyVerificationCodeRequest(instanceView(), email, code);
    }

    private AuthenticationPluginInstanceView instanceView() {
        return new AuthenticationPluginInstanceView("email-code", EmailCodePlugin.SYSTEM_PLUGIN_EMAIL_CODE,
                "Email Login", CONFIG);
    }

    private AuthTraceView traceView() {
        return new AuthTraceView("trace-1", "login-1", "email-code",
                null, 1000, 4600);
    }

    private LocalAccountView user(String email, String username, String displayName,
                                 boolean enabled, boolean locked, boolean archived) {
        return user(email, username, displayName, enabled, locked, archived, false);
    }

    private LocalAccountView user(String email, String username, String displayName,
                                 boolean enabled, boolean locked, boolean archived, boolean temporarilyLocked) {
        return new LocalAccountView(1L, "E_" + username, username, displayName, email, null,
                enabled, locked, archived, temporarilyLocked);
    }

    private AuthTraceView secondTraceView(Long expectedUserId) {
        return new AuthTraceView("trace-1", "login-1", "email-code",
                null, 1000, 4600, expectedUserId);
    }

    private LocalAccountView userWithId(long userId, String email, String username, String displayName,
                                        boolean enabled, boolean locked, boolean archived) {
        return new LocalAccountView(userId, "E_" + username, username, displayName, email, null,
                enabled, locked, archived, false);
    }

    private String wrongCode(String code) {
        return "000000".equals(code) ? "111111" : "000000";
    }

    private String extractCode(String body) {
        Matcher matcher = CODE_PATTERN.matcher(body);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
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
            users.put(user.email(), user);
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

    private static final class CapturingEmailCodeSender implements EmailCodeSender {

        private final List<EmailCodeMessage> messages = new ArrayList<>();
        private RuntimeException failure;

        @Override
        public void send(EmailCodePluginConfig config, EmailCodeMessage message) {
            if (failure != null) {
                throw failure;
            }
            messages.add(message);
        }
    }

    private static final class InMemoryChallengeStore implements EmailCodeChallengeStore {

        private final Map<String, EmailCodeChallenge> challenges = new HashMap<>();
        /** 按邮箱记录的窗口失败计数替身（真实键材料由缓存 Store 测试覆盖）。 */
        private final Map<String, Long> failuresByEmail = new HashMap<>();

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

        @Override
        public long failureCountByEmail(String email) {
            return failuresByEmail.getOrDefault(email, 0L);
        }

        @Override
        public long incrementFailuresByEmail(String email, long now) {
            long updated = failureCountByEmail(email) + 1;
            failuresByEmail.put(email, updated);
            return updated;
        }

        @Override
        public void clearFailuresByEmail(String email) {
            failuresByEmail.remove(email);
        }
    }
}
