package com.cu.sso.plugin.email;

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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
    private final FakeUserDirectory users = new FakeUserDirectory();
    private final InMemoryChallengeRepository challenges = new InMemoryChallengeRepository();
    private final CapturingEmailCodeSender sender = new CapturingEmailCodeSender();
    private final EmailCodeHasher hasher = new EmailCodeHasher();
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

        assertThatThrownBy(() -> plugin.sendCode(sendRequest("user@example.com"), traceView()))
                .isInstanceOf(AuthenticationPluginException.class)
                .extracting("wireCode")
                .isEqualTo("USER_IS_LOCKED");
        assertThat(sender.messages).isEmpty();
        assertThat(challenges.findByTraceId("trace-1")).isEmpty();
    }

    @Test
    void sendWithinCooldownRejected() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        plugin.sendCode(sendRequest("user@example.com"), traceView());

        assertThatThrownBy(() -> plugin.sendCode(sendRequest("user@example.com"), traceView()))
                .isInstanceOf(AuthenticationPluginException.class)
                .extracting("wireCode")
                .isEqualTo("VERIFICATION_CODE_RESEND_TOO_SOON");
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
        sender.failure = new AuthenticationPluginException(
                PluginErrorCode.EMAIL_SEND_FAILED, "EMAIL_SEND_FAILED");

        assertThatThrownBy(() -> plugin.sendCode(sendRequest("user@example.com"), traceView()))
                .isInstanceOf(AuthenticationPluginException.class)
                .extracting("wireCode")
                .isEqualTo("EMAIL_SEND_FAILED");
        assertThat(challenges.findByTraceId("trace-1")).isEmpty();
    }

    @Test
    void verifyCorrectCodeConsumesAndReturnsIdentity() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        plugin.sendCode(sendRequest("user@example.com"), traceView());
        String code = extractCode(sender.messages.get(0).body());

        AuthResult result = plugin.verifyCode(verifyRequest("user@example.com", code), traceView());

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getUsername()).isEqualTo("admin");
        assertThat(result.getUserId()).isEqualTo(1L);
        assertThat(result.getEmployeeNo()).isEqualTo("E_admin");
        assertThat(result.getDisplayName()).isEqualTo("Administrator");
        assertThat(result.getExternalSubject()).isEqualTo("user@example.com");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt()).isEqualTo(1000);

        AuthResult replay = plugin.verifyCode(verifyRequest("user@example.com", code), traceView());
        assertThat(replay.isSuccess()).isFalse();
        assertThat(replay.getErrorCode()).isEqualTo("VERIFICATION_CODE_INVALID");
    }

    @Test
    void verifyWrongCodeIncrementsAttempts() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        plugin.sendCode(sendRequest("user@example.com"), traceView());
        String code = extractCode(sender.messages.get(0).body());
        String wrong = "000000".equals(code) ? "111111" : "000000";

        AuthResult result = plugin.verifyCode(verifyRequest("user@example.com", wrong), traceView());

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorCode()).isEqualTo("VERIFICATION_CODE_INVALID");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getAttempts()).isEqualTo(1);
    }

    @Test
    void verifyExpiredCodeFailsWithoutConsuming() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        plugin.sendCode(sendRequest("user@example.com"), traceView());
        String code = extractCode(sender.messages.get(0).body());
        clock.advanceSeconds(301);

        AuthResult result = plugin.verifyCode(verifyRequest("user@example.com", code), traceView());

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorCode()).isEqualTo("VERIFICATION_CODE_EXPIRED");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt()).isNull();
    }

    @Test
    void verifyTooManyAttemptsInvalidatesChallenge() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        plugin.sendCode(sendRequest("user@example.com"), traceView());
        String code = extractCode(sender.messages.get(0).body());
        String wrong = "000000".equals(code) ? "111111" : "000000";

        plugin.verifyCode(verifyRequest("user@example.com", wrong), traceView());
        plugin.verifyCode(verifyRequest("user@example.com", wrong), traceView());
        AuthResult third = plugin.verifyCode(verifyRequest("user@example.com", wrong), traceView());

        assertThat(third.isSuccess()).isFalse();
        assertThat(third.getErrorCode()).isEqualTo("VERIFICATION_CODE_ATTEMPTS_EXCEEDED");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt()).isNotNull();

        AuthResult afterLimit = plugin.verifyCode(verifyRequest("user@example.com", code), traceView());
        assertThat(afterLimit.isSuccess()).isFalse();
        assertThat(afterLimit.getErrorCode()).isEqualTo("VERIFICATION_CODE_ATTEMPTS_EXCEEDED");
    }

    @Test
    void verifyEmailMismatchIncrementsAttempts() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        users.add(user("other@example.com", "other", "Other", true, false, false));
        plugin.sendCode(sendRequest("user@example.com"), traceView());
        String code = extractCode(sender.messages.get(0).body());

        AuthResult result = plugin.verifyCode(verifyRequest("other@example.com", code), traceView());

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorCode()).isEqualTo("VERIFICATION_CODE_INVALID");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getAttempts()).isEqualTo(1);
    }

    @Test
    void verifyAccountStatusChangeFailsWithoutConsuming() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        plugin.sendCode(sendRequest("user@example.com"), traceView());
        String code = extractCode(sender.messages.get(0).body());
        users.add(user("user@example.com", "admin", "Administrator", true, true, false));

        AuthResult result = plugin.verifyCode(verifyRequest("user@example.com", code), traceView());

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorCode()).isEqualTo("USER_IS_LOCKED");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getConsumedAt()).isNull();
    }

    @Test
    void verifyMalformedCodeFailsWithoutIncrementingAttempts() {
        users.add(user("user@example.com", "admin", "Administrator", true, false, false));
        plugin.sendCode(sendRequest("user@example.com"), traceView());

        AuthResult result = plugin.verifyCode(verifyRequest("user@example.com", "abc"), traceView());

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorCode()).isEqualTo("VERIFICATION_CODE_INVALID");
        assertThat(challenges.findByTraceId("trace-1").orElseThrow().getAttempts()).isZero();
    }

    private VerificationCodeRequest sendRequest(String email) {
        return new VerificationCodeRequest(instanceView(), email, null);
    }

    private VerificationCodeRequest verifyRequest(String email, String code) {
        return new VerificationCodeRequest(instanceView(), email, code);
    }

    private AuthenticationPluginInstanceView instanceView() {
        return new AuthenticationPluginInstanceView("email-code", "system_plugin_email_code",
                "Email Login", CONFIG);
    }

    private AuthTraceView traceView() {
        return new AuthTraceView("trace-1", "login-1", "email-code", "auth_uuid_email_code",
                null, 1000, 4600);
    }

    private UserView user(String email, String username, String displayName,
                                 boolean enabled, boolean locked, boolean archived) {
        return new UserView(1L, "E_" + username, username, displayName, email, null,
                enabled, locked, archived);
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

    private static final class InMemoryChallengeRepository implements EmailCodeChallengeRepository {

        private final Map<String, EmailCodeChallenge> challenges = new HashMap<>();

        @Override
        public void initializeSchema() {
        }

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
}
