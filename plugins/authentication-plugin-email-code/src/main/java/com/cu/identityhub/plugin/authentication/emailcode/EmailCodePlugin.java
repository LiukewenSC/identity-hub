package com.cu.identityhub.plugin.authentication.emailcode;

import com.cu.identityhub.core.exception.ErrorDefinition;
import com.cu.identityhub.plugin.authentication.core.VerificationCodeAuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import com.cu.identityhub.plugin.authentication.core.host.PluginBootstrap;
import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthTraceView;
import com.cu.identityhub.plugin.authentication.core.model.SendVerificationCodeRequest;
import com.cu.identityhub.plugin.authentication.core.model.VerifyVerificationCodeRequest;
import com.cu.identityhub.plugin.authentication.core.host.AuthenticationFailureRecorder;
import com.cu.identityhub.plugin.authentication.core.host.LocalAccountLookup;
import com.cu.identityhub.plugin.authentication.core.model.LocalAccountView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

/**
 * 邮箱验证码插件：通过宿主回调按邮箱定位本地账号，发送一次性验证码，
 * 校验成功后返回身份。认证轨迹的核验与回填由宿主独占。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class EmailCodePlugin implements VerificationCodeAuthenticationPlugin {

    /** 插件类型 ID。 */
    public static final String SYSTEM_PLUGIN_EMAIL_CODE = "system_plugin_email_code";

    /** 发送失败诊断日志；不记录邮箱、验证码或邮件正文。 */
    private static final Logger log = LoggerFactory.getLogger(EmailCodePlugin.class);

    private static final int FALLBACK_TRACE_TTL_SECONDS = 3600;

    private final LocalAccountLookup accountLookup;
    private final AuthenticationFailureRecorder failureRecorder;
    private final EmailCodeChallengeStore challengeStore;
    private final EmailCodeGenerator codeGenerator;
    private final EmailCodeHasher codeHasher;
    private final EmailCodeSender emailCodeSender;
    private final Clock clock;

    private int traceTtlSeconds = FALLBACK_TRACE_TTL_SECONDS;

    public EmailCodePlugin(LocalAccountLookup accountLookup,
                           AuthenticationFailureRecorder failureRecorder,
                           EmailCodeChallengeStore challengeStore,
                           EmailCodeGenerator codeGenerator,
                           EmailCodeHasher codeHasher,
                           EmailCodeSender emailCodeSender) {
        this(accountLookup, failureRecorder, challengeStore, codeGenerator, codeHasher, emailCodeSender,
                Clock.systemUTC());
    }

    public EmailCodePlugin(LocalAccountLookup accountLookup,
                           AuthenticationFailureRecorder failureRecorder,
                           EmailCodeChallengeStore challengeStore,
                           EmailCodeGenerator codeGenerator,
                           EmailCodeHasher codeHasher,
                           EmailCodeSender emailCodeSender,
                           Clock clock) {
        this.accountLookup = accountLookup;
        this.failureRecorder = failureRecorder;
        this.challengeStore = challengeStore;
        this.codeGenerator = codeGenerator;
        this.codeHasher = codeHasher;
        this.emailCodeSender = emailCodeSender;
        this.clock = clock;
    }

    @Override
    public void initialize(PluginBootstrap bootstrap) {
        this.traceTtlSeconds = bootstrap.traceTtlSeconds() > 0
                ? bootstrap.traceTtlSeconds() : FALLBACK_TRACE_TTL_SECONDS;
    }

    @Override
    public String authenticationPluginId() {
        return SYSTEM_PLUGIN_EMAIL_CODE;
    }

    @Override
    public String displayName() {
        return "Email Login";
    }

    @Override
    public String buildAuthUrl(AuthenticationPluginInstanceView instanceView, String traceId, String redirectUri) {
        return "/frontend/login/#/email-code?traceId=" + traceId
                + "&authenticationPluginInstanceId=" + instanceView.authenticationPluginInstanceId();
    }

    @Override
    public boolean supportFirstAuth() {
        return true;
    }

    @Override
    public boolean supportSecondAuth() {
        return false;
    }

    @Override
    public int sendCode(SendVerificationCodeRequest request, AuthTraceView trace) {
        EmailCodePluginConfig config = EmailCodePluginConfig.fromJson(
                request.authenticationPluginInstanceView().attributes());
        String email = normalizeEmail(request.destination());
        if (!EmailAddressValidator.isValid(email)) {
            throw AuthenticationException.invalidRequest(AuthenticationPluginErrors.INVALID_EMAIL_ADDRESS);
        }

        Optional<LocalAccountView> user = accountLookup.findByEmail(email);
        if (user.isEmpty()) {
            // 未知邮箱统一按成功处理，避免通过发送接口枚举本地账号。
            return config.getResendIntervalSeconds();
        }
        LocalAccountView account = user.get();
        if (!isAccountUsable(account)) {
            throw AuthenticationException.failed(accountStatusError(account));
        }

        long now = Instant.now(clock).getEpochSecond();
        Optional<EmailCodeChallenge> existing = challengeStore.findByTraceId(trace.traceId());
        if (existing.isPresent()
                && existing.get().getLastSentAt() + config.getResendIntervalSeconds() > now) {
            throw AuthenticationException.invalidRequest(
                    AuthenticationPluginErrors.VERIFICATION_CODE_RESEND_TOO_SOON);
        }

        String code = codeGenerator.generate(config.getCodeLength());
        String salt = codeHasher.newSalt();
        EmailCodeChallenge challenge = new EmailCodeChallenge();
        challenge.setTraceId(trace.traceId());
        challenge.setEmail(email);
        challenge.setCodeSalt(salt);
        challenge.setCodeHash(codeHasher.hash(salt, code));
        challenge.setAttempts(0);
        challenge.setCreatedAt(now);
        long codeExpiresAt = now + Math.min(config.getCodeTtlSeconds(), traceTtlSeconds);
        challenge.setExpiresAt(Math.min(codeExpiresAt, trace.expiresAt()));
        challenge.setLastSentAt(now);
        challengeStore.saveOrReplace(challenge);

        try {
            emailCodeSender.send(config, new EmailCodeMessage(email, config.getSubject(), body(code, config)));
        } catch (RuntimeException e) {
            // 邮件未发出时删除刚写入的挑战，避免用户拿到一个永远不会到达的验证码状态。
            challengeStore.deleteByTraceId(trace.traceId());
            if (e instanceof AuthenticationException authenticationException) {
                throw authenticationException;
            }
            log.warn("Email verification code send failed: exception={}",
                    e.getClass().getSimpleName());
            throw AuthenticationException.channelFailure(AuthenticationPluginErrors.EMAIL_SEND_FAILED);
        }
        return config.getResendIntervalSeconds();
    }

    @Override
    public AuthResult verifyCode(VerifyVerificationCodeRequest request, AuthTraceView trace) {
        EmailCodePluginConfig config = EmailCodePluginConfig.fromJson(
                request.authenticationPluginInstanceView().attributes());
        String email = normalizeEmail(request.destination());
        if (!EmailAddressValidator.isValid(email)) {
            throw AuthenticationException.invalidRequest(AuthenticationPluginErrors.INVALID_EMAIL_ADDRESS);
        }
        String code = request.code().trim();
        if (!code.matches("\\d{" + config.getCodeLength() + "}")) {
            throw invalidCode();
        }

        Optional<EmailCodeChallenge> existing = challengeStore.findByTraceId(trace.traceId());
        if (existing.isEmpty()) {
            throw invalidCode();
        }
        EmailCodeChallenge challenge = existing.get();
        long now = Instant.now(clock).getEpochSecond();
        if (challenge.getExpiresAt() <= now) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.VERIFICATION_CODE_EXPIRED);
        }
        if (challenge.getAttempts() >= config.getMaxAttempts()) {
            throw attemptsExceeded();
        }
        if (challenge.getConsumedAt() != null) {
            throw invalidCode();
        }

        if (!email.equals(challenge.getEmail())) {
            challengeStore.incrementAttempts(trace.traceId(), config.getMaxAttempts(), now);
            reportFailureByEmail(email);
            throw attemptsOrInvalid(trace.traceId(), config);
        }
        if (!codeHasher.matches(challenge.getCodeSalt(), code, challenge.getCodeHash())) {
            challengeStore.incrementAttempts(trace.traceId(), config.getMaxAttempts(), now);
            reportFailureByEmail(email);
            throw attemptsOrInvalid(trace.traceId(), config);
        }

        Optional<LocalAccountView> user = accountLookup.findByEmail(email);
        if (user.isEmpty()) {
            throw invalidCode();
        }
        LocalAccountView account = user.get();
        if (!isAccountUsable(account)) {
            throw AuthenticationException.failed(accountStatusError(account));
        }

        if (challengeStore.consume(trace.traceId(), now) != 1) {
            throw invalidCode();
        }
        return AuthResult.success(account.username(), account.userId(),
                account.employeeNo(), account.displayName(), email);
    }

    private AuthenticationException attemptsOrInvalid(String traceId, EmailCodePluginConfig config) {
        return challengeStore.findByTraceId(traceId)
                .filter(challenge -> challenge.getAttempts() >= config.getMaxAttempts())
                .map(challenge -> attemptsExceeded())
                .orElseGet(this::invalidCode);
    }

    private AuthenticationException invalidCode() {
        return AuthenticationException.failed(AuthenticationPluginErrors.VERIFICATION_CODE_INVALID);
    }

    private AuthenticationException attemptsExceeded() {
        return AuthenticationException.failed(AuthenticationPluginErrors.VERIFICATION_CODE_ATTEMPTS_EXCEEDED);
    }

    /** 验证码不匹配时按邮箱补查用户并上报失败；查不到人则本次不计数。 */
    private void reportFailureByEmail(String email) {
        accountLookup.findByEmail(email).ifPresent(user -> failureRecorder.recordFailure(user.userId()));
    }

    private boolean isAccountUsable(LocalAccountView account) {
        return account.enabled() && !account.locked() && !account.temporarilyLocked() && !account.archived();
    }

    private ErrorDefinition accountStatusError(LocalAccountView account) {
        if (account.locked() || account.temporarilyLocked()) {
            return AuthenticationPluginErrors.USER_IS_LOCKED;
        }
        if (!account.enabled()) {
            return AuthenticationPluginErrors.USER_IS_NOT_ENABLED;
        }
        if (account.archived()) {
            return AuthenticationPluginErrors.USER_IS_ARCHIVED;
        }
        return AuthenticationPluginErrors.USER_NOT_FOUND;
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private String body(String code, EmailCodePluginConfig config) {
        long minutes = Math.max(1, config.getCodeTtlSeconds() / 60);
        return "Your login verification code is " + code + ".\n\n"
                + "It expires in " + minutes + " minutes.\n"
                + "If you did not request this code, ignore this email.";
    }
}
