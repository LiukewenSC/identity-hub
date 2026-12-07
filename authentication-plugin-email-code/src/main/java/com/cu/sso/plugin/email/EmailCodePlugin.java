package com.cu.sso.plugin.email;

import com.cu.sso.plugin.core.VerificationCodeAuthenticationPlugin;
import com.cu.sso.plugin.core.host.PluginBootstrap;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.plugin.core.model.AuthenticationPluginInstanceView;
import com.cu.sso.plugin.core.model.AuthTraceView;
import com.cu.sso.plugin.core.model.PluginErrorCode;
import com.cu.sso.plugin.core.model.VerificationCodeRequest;
import com.cu.sso.user.directory.UserAccountView;
import com.cu.sso.user.directory.UserDirectory;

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

    private static final int FALLBACK_TRACE_TTL_SECONDS = 3600;

    private static final String AUTHENTICATION_FAILED = "AUTHENTICATION_FAILED";
    private static final String USER_NOT_FOUND = "USER_NOT_FOUND";
    private static final String USER_IS_LOCKED = "USER_IS_LOCKED";
    private static final String USER_IS_NOT_ENABLED = "USER_IS_NOT_ENABLED";
    private static final String USER_IS_ARCHIVED = "USER_IS_ARCHIVED";

    private final UserDirectory userDirectory;
    private final EmailCodeChallengeRepository challengeRepository;
    private final EmailCodeGenerator codeGenerator;
    private final EmailCodeHasher codeHasher;
    private final EmailCodeSender emailCodeSender;
    private final Clock clock;

    private int traceTtlSeconds = FALLBACK_TRACE_TTL_SECONDS;

    public EmailCodePlugin(UserDirectory userDirectory,
                           EmailCodeChallengeRepository challengeRepository,
                           EmailCodeGenerator codeGenerator,
                           EmailCodeHasher codeHasher,
                           EmailCodeSender emailCodeSender) {
        this(userDirectory, challengeRepository, codeGenerator, codeHasher, emailCodeSender,
                Clock.systemUTC());
    }

    public EmailCodePlugin(UserDirectory userDirectory,
                           EmailCodeChallengeRepository challengeRepository,
                           EmailCodeGenerator codeGenerator,
                           EmailCodeHasher codeHasher,
                           EmailCodeSender emailCodeSender,
                           Clock clock) {
        this.userDirectory = userDirectory;
        this.challengeRepository = challengeRepository;
        this.codeGenerator = codeGenerator;
        this.codeHasher = codeHasher;
        this.emailCodeSender = emailCodeSender;
        this.clock = clock;
    }

    @Override
    public void initialize(PluginBootstrap bootstrap) {
        this.traceTtlSeconds = bootstrap.traceTtlSeconds() > 0
                ? bootstrap.traceTtlSeconds() : FALLBACK_TRACE_TTL_SECONDS;
        challengeRepository.initializeSchema();
    }

    @Override
    public String authenticationPluginId() {
        return "system_plugin_email_code";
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
            throw new AuthenticationPluginException(
                    PluginErrorCode.INVALID_EMAIL_ADDRESS, "INVALID_EMAIL_ADDRESS");
        }

        Optional<UserAccountView> user = userDirectory.findByEmail(email);
        if (user.isEmpty()) {
            // 未知邮箱统一按成功处理，避免通过发送接口枚举本地账号。
            return config.getResendIntervalSeconds();
        }
        UserAccountView account = user.get();
        if (!isAccountUsable(account)) {
            throw new AuthenticationPluginException(
                    PluginErrorCode.AUTHENTICATION_FAILED, accountStatusWireCode(account));
        }

        long now = Instant.now(clock).getEpochSecond();
        Optional<EmailCodeChallenge> existing = challengeRepository.findByTraceId(trace.getTraceId());
        if (existing.isPresent()
                && existing.get().getLastSentAt() + config.getResendIntervalSeconds() > now) {
            throw new AuthenticationPluginException(
                    PluginErrorCode.VERIFICATION_CODE_RESEND_TOO_SOON, "VERIFICATION_CODE_RESEND_TOO_SOON");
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
        challengeRepository.saveOrReplace(challenge);

        try {
            emailCodeSender.send(config, new EmailCodeMessage(email, config.getSubject(), body(code, config)));
        } catch (RuntimeException e) {
            // 邮件未发出时删除刚写入的挑战，避免用户拿到一个永远不会到达的验证码状态。
            challengeRepository.deleteByTraceId(trace.getTraceId());
            if (e instanceof AuthenticationPluginException pluginException) {
                throw pluginException;
            }
            throw new AuthenticationPluginException(PluginErrorCode.EMAIL_SEND_FAILED, "EMAIL_SEND_FAILED");
        }
        return config.getResendIntervalSeconds();
    }

    @Override
    public AuthResult verifyCode(VerificationCodeRequest request, AuthTraceView trace) {
        EmailCodePluginConfig config = EmailCodePluginConfig.fromJson(
                request.getAuthenticationPluginInstanceView().getAttributes());
        String email = normalizeEmail(request.getDestination());
        if (!EmailAddressValidator.isValid(email)) {
            return AuthResult.failure(PluginErrorCode.INVALID_EMAIL_ADDRESS,
                    "INVALID_EMAIL_ADDRESS", AUTHENTICATION_FAILED);
        }
        String code = request.getCode() == null ? "" : request.getCode().trim();
        if (!code.matches("\\d{" + config.getCodeLength() + "}")) {
            return invalidCode();
        }

        Optional<EmailCodeChallenge> existing = challengeRepository.findByTraceId(trace.getTraceId());
        if (existing.isEmpty()) {
            return invalidCode();
        }
        EmailCodeChallenge challenge = existing.get();
        long now = Instant.now(clock).getEpochSecond();
        if (challenge.getExpiresAt() <= now) {
            return AuthResult.failure(PluginErrorCode.VERIFICATION_CODE_EXPIRED,
                    "VERIFICATION_CODE_EXPIRED", AUTHENTICATION_FAILED);
        }
        if (challenge.getAttempts() >= config.getMaxAttempts()) {
            return attemptsExceeded();
        }
        if (challenge.getConsumedAt() != null) {
            return invalidCode();
        }

        if (!email.equals(challenge.getEmail())) {
            challengeRepository.incrementAttempts(trace.getTraceId(), config.getMaxAttempts(), now);
            return attemptsOrInvalid(trace.getTraceId(), config);
        }
        if (!codeHasher.matches(challenge.getCodeSalt(), code, challenge.getCodeHash())) {
            challengeRepository.incrementAttempts(trace.getTraceId(), config.getMaxAttempts(), now);
            return attemptsOrInvalid(trace.getTraceId(), config);
        }

        Optional<UserAccountView> user = userDirectory.findByEmail(email);
        if (user.isEmpty()) {
            return invalidCode();
        }
        UserAccountView account = user.get();
        if (!isAccountUsable(account)) {
            return AuthResult.failure(PluginErrorCode.AUTHENTICATION_FAILED,
                    accountStatusWireCode(account), AUTHENTICATION_FAILED);
        }

        if (challengeRepository.consume(trace.getTraceId(), now) != 1) {
            return invalidCode();
        }
        AuthResult result = AuthResult.success(account.getUsername(), account.getUuid(), account.getDisplayName());
        result.setExternalSubject(email);
        return result;
    }

    private AuthResult attemptsOrInvalid(String traceId, EmailCodePluginConfig config) {
        return challengeRepository.findByTraceId(traceId)
                .filter(challenge -> challenge.getAttempts() >= config.getMaxAttempts())
                .map(challenge -> attemptsExceeded())
                .orElseGet(this::invalidCode);
    }

    private AuthResult invalidCode() {
        return AuthResult.failure(PluginErrorCode.VERIFICATION_CODE_INVALID,
                "VERIFICATION_CODE_INVALID", AUTHENTICATION_FAILED);
    }

    private AuthResult attemptsExceeded() {
        return AuthResult.failure(PluginErrorCode.VERIFICATION_CODE_ATTEMPTS_EXCEEDED,
                "VERIFICATION_CODE_ATTEMPTS_EXCEEDED", AUTHENTICATION_FAILED);
    }

    private boolean isAccountUsable(UserAccountView account) {
        return account.isEnabled() && !account.isLocked() && !account.isArchived();
    }

    private String accountStatusWireCode(UserAccountView account) {
        if (account.isLocked()) {
            return USER_IS_LOCKED;
        }
        if (!account.isEnabled()) {
            return USER_IS_NOT_ENABLED;
        }
        if (account.isArchived()) {
            return USER_IS_ARCHIVED;
        }
        return USER_NOT_FOUND;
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
