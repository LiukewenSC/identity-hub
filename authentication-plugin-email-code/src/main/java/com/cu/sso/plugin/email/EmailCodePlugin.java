package com.cu.sso.plugin.email;

import com.cu.sso.core.exception.ErrorDefinition;
import com.cu.sso.plugin.core.VerificationCodeAuthenticationPlugin;
import com.cu.sso.plugin.core.exception.AuthenticationException;
import com.cu.sso.plugin.core.exception.AuthenticationPluginErrors;
import com.cu.sso.plugin.core.host.PluginBootstrap;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.AuthenticationPluginInstanceView;
import com.cu.sso.plugin.core.model.AuthTraceView;
import com.cu.sso.plugin.core.model.VerificationCodeRequest;
import com.cu.sso.user.directory.UserDirectory;
import com.cu.sso.user.directory.UserView;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

/**
 * 邮箱验证码插件：通过用户目录按邮箱定位本地账号，发送一次性验证码，
 * 校验成功后返回身份。认证轨迹的核验与回填由宿主独占。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class EmailCodePlugin implements VerificationCodeAuthenticationPlugin {

    /** 插件类型 ID。 */
    public static final String SYSTEM_PLUGIN_EMAIL_CODE = "system_plugin_email_code";

    private static final int FALLBACK_TRACE_TTL_SECONDS = 3600;

    private final UserDirectory userDirectory;
    private final EmailCodeChallengeStore challengeStore;
    private final EmailCodeGenerator codeGenerator;
    private final EmailCodeHasher codeHasher;
    private final EmailCodeSender emailCodeSender;
    private final Clock clock;

    private int traceTtlSeconds = FALLBACK_TRACE_TTL_SECONDS;

    public EmailCodePlugin(UserDirectory userDirectory,
                           EmailCodeChallengeStore challengeStore,
                           EmailCodeGenerator codeGenerator,
                           EmailCodeHasher codeHasher,
                           EmailCodeSender emailCodeSender) {
        this(userDirectory, challengeStore, codeGenerator, codeHasher, emailCodeSender,
                Clock.systemUTC());
    }

    public EmailCodePlugin(UserDirectory userDirectory,
                           EmailCodeChallengeStore challengeStore,
                           EmailCodeGenerator codeGenerator,
                           EmailCodeHasher codeHasher,
                           EmailCodeSender emailCodeSender,
                           Clock clock) {
        this.userDirectory = userDirectory;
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
                + "&authenticationPluginInstanceId=" + instanceView.getAuthenticationPluginInstanceId();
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
    public int sendCode(VerificationCodeRequest request, AuthTraceView trace) {
        EmailCodePluginConfig config = EmailCodePluginConfig.fromJson(
                request.getAuthenticationPluginInstanceView().getAttributes());
        String email = normalizeEmail(request.getDestination());
        if (!EmailAddressValidator.isValid(email)) {
            throw AuthenticationException.invalidRequest(AuthenticationPluginErrors.INVALID_EMAIL_ADDRESS);
        }

        Optional<UserView> user = userDirectory.findByEmail(email);
        if (user.isEmpty()) {
            // 未知邮箱统一按成功处理，避免通过发送接口枚举本地账号。
            return config.getResendIntervalSeconds();
        }
        UserView account = user.get();
        if (!isAccountUsable(account)) {
            throw AuthenticationException.failed(accountStatusError(account));
        }

        long now = Instant.now(clock).getEpochSecond();
        Optional<EmailCodeChallenge> existing = challengeStore.findByTraceId(trace.getTraceId());
        if (existing.isPresent()
                && existing.get().getLastSentAt() + config.getResendIntervalSeconds() > now) {
            throw AuthenticationException.invalidRequest(
                    AuthenticationPluginErrors.VERIFICATION_CODE_RESEND_TOO_SOON);
        }

        String code = codeGenerator.generate(config.getCodeLength());
        String salt = codeHasher.newSalt();
        EmailCodeChallenge challenge = new EmailCodeChallenge();
        challenge.setTraceId(trace.getTraceId());
        challenge.setEmail(email);
        challenge.setCodeSalt(salt);
        challenge.setCodeHash(codeHasher.hash(salt, code));
        challenge.setAttempts(0);
        challenge.setCreatedAt(now);
        long codeExpiresAt = now + Math.min(config.getCodeTtlSeconds(), traceTtlSeconds);
        challenge.setExpiresAt(Math.min(codeExpiresAt, trace.getExpiresAt()));
        challenge.setLastSentAt(now);
        challengeStore.saveOrReplace(challenge);

        try {
            emailCodeSender.send(config, new EmailCodeMessage(email, config.getSubject(), body(code, config)));
        } catch (RuntimeException e) {
            // 邮件未发出时删除刚写入的挑战，避免用户拿到一个永远不会到达的验证码状态。
            challengeStore.deleteByTraceId(trace.getTraceId());
            if (e instanceof AuthenticationException authenticationException) {
                throw authenticationException;
            }
            throw AuthenticationException.channelFailure(AuthenticationPluginErrors.EMAIL_SEND_FAILED);
        }
        return config.getResendIntervalSeconds();
    }

    @Override
    public AuthResult verifyCode(VerificationCodeRequest request, AuthTraceView trace) {
        EmailCodePluginConfig config = EmailCodePluginConfig.fromJson(
                request.getAuthenticationPluginInstanceView().getAttributes());
        String email = normalizeEmail(request.getDestination());
        if (!EmailAddressValidator.isValid(email)) {
            throw AuthenticationException.invalidRequest(AuthenticationPluginErrors.INVALID_EMAIL_ADDRESS);
        }
        String code = request.getCode() == null ? "" : request.getCode().trim();
        if (!code.matches("\\d{" + config.getCodeLength() + "}")) {
            throw invalidCode();
        }

        Optional<EmailCodeChallenge> existing = challengeStore.findByTraceId(trace.getTraceId());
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
            challengeStore.incrementAttempts(trace.getTraceId(), config.getMaxAttempts(), now);
            throw attemptsOrInvalid(trace.getTraceId(), config);
        }
        if (!codeHasher.matches(challenge.getCodeSalt(), code, challenge.getCodeHash())) {
            challengeStore.incrementAttempts(trace.getTraceId(), config.getMaxAttempts(), now);
            throw attemptsOrInvalid(trace.getTraceId(), config);
        }

        Optional<UserView> user = userDirectory.findByEmail(email);
        if (user.isEmpty()) {
            throw invalidCode();
        }
        UserView account = user.get();
        if (!isAccountUsable(account)) {
            throw AuthenticationException.failed(accountStatusError(account));
        }

        if (challengeStore.consume(trace.getTraceId(), now) != 1) {
            throw invalidCode();
        }
        AuthResult result = AuthResult.success(account.getUsername(), account.getId(),
                account.getEmployeeNo(), account.getDisplayName());
        result.setExternalSubject(email);
        return result;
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

    private boolean isAccountUsable(UserView account) {
        return account.isEnabled() && !account.isLocked() && !account.isArchived();
    }

    private ErrorDefinition accountStatusError(UserView account) {
        if (account.isLocked()) {
            return AuthenticationPluginErrors.USER_IS_LOCKED;
        }
        if (!account.isEnabled()) {
            return AuthenticationPluginErrors.USER_IS_NOT_ENABLED;
        }
        if (account.isArchived()) {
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
