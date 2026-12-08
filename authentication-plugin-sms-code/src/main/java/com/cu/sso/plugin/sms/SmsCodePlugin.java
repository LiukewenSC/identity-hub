package com.cu.sso.plugin.sms;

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
import java.util.Optional;

/**
 * 短信验证码插件：通过用户目录按手机号定位本地账号，发送一次性验证码，
 * 校验成功后返回身份。认证轨迹的核验与回填由宿主独占。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SmsCodePlugin implements VerificationCodeAuthenticationPlugin {

    private static final int FALLBACK_TRACE_TTL_SECONDS = 3600;
    private static final long SECONDS_PER_DAY = 86400L;

    private static final String AUTHENTICATION_FAILED = "AUTHENTICATION_FAILED";
    private static final String USER_NOT_FOUND = "USER_NOT_FOUND";
    private static final String USER_IS_LOCKED = "USER_IS_LOCKED";
    private static final String USER_IS_NOT_ENABLED = "USER_IS_NOT_ENABLED";
    private static final String USER_IS_ARCHIVED = "USER_IS_ARCHIVED";

    private final UserDirectory userDirectory;
    private final SmsCodeChallengeRepository challengeRepository;
    private final SmsCodeGenerator codeGenerator;
    private final SmsCodeHasher codeHasher;
    private final SmsCodeSender smsCodeSender;
    private final PhoneNumberNormalizer phoneNumberNormalizer;
    private final Clock clock;

    private int traceTtlSeconds = FALLBACK_TRACE_TTL_SECONDS;

    public SmsCodePlugin(UserDirectory userDirectory,
                         SmsCodeChallengeRepository challengeRepository,
                         SmsCodeGenerator codeGenerator,
                         SmsCodeHasher codeHasher,
                         SmsCodeSender smsCodeSender,
                         PhoneNumberNormalizer phoneNumberNormalizer) {
        this(userDirectory, challengeRepository, codeGenerator, codeHasher, smsCodeSender,
                phoneNumberNormalizer, Clock.systemUTC());
    }

    public SmsCodePlugin(UserDirectory userDirectory,
                         SmsCodeChallengeRepository challengeRepository,
                         SmsCodeGenerator codeGenerator,
                         SmsCodeHasher codeHasher,
                         SmsCodeSender smsCodeSender,
                         PhoneNumberNormalizer phoneNumberNormalizer,
                         Clock clock) {
        this.userDirectory = userDirectory;
        this.challengeRepository = challengeRepository;
        this.codeGenerator = codeGenerator;
        this.codeHasher = codeHasher;
        this.smsCodeSender = smsCodeSender;
        this.phoneNumberNormalizer = phoneNumberNormalizer;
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
        return "system_plugin_sms_code";
    }

    @Override
    public String displayName() {
        return "SMS Login";
    }

    @Override
    public String buildAuthUrl(AuthenticationPluginInstanceView instanceView, String traceId, String redirectUri) {
        return "/frontend/login/#/sms-code?traceId=" + traceId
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
        SmsCodePluginConfig config = SmsCodePluginConfig.fromJson(
                request.getAuthenticationPluginInstanceView().getAttributes());
        String phone = phoneNumberNormalizer.normalize(request.getDestination(), config.getPhoneRegion());

        Optional<UserAccountView> user = userDirectory.findByPhone(phone);
        if (user.isEmpty()) {
            // 未知手机号统一按成功处理，避免通过发送接口枚举本地账号。
            return config.getResendIntervalSeconds();
        }
        UserAccountView account = user.get();
        if (!isAccountUsable(account)) {
            throw new AuthenticationPluginException(
                    PluginErrorCode.AUTHENTICATION_FAILED, accountStatusWireCode(account));
        }

        long now = Instant.now(clock).getEpochSecond();
        Optional<SmsCodeChallenge> existing = challengeRepository.findByTraceId(trace.getTraceId());
        if (existing.isPresent()
                && existing.get().getLastSentAt() + config.getResendIntervalSeconds() > now) {
            throw new AuthenticationPluginException(
                    PluginErrorCode.VERIFICATION_CODE_RESEND_TOO_SOON,
                    "VERIFICATION_CODE_RESEND_TOO_SOON");
        }

        long latestSentAt = challengeRepository.latestSentAtByPhone(phone);
        if (latestSentAt + config.getPhoneResendIntervalSeconds() > now) {
            throw new AuthenticationPluginException(
                    PluginErrorCode.VERIFICATION_CODE_RESEND_TOO_SOON,
                    "VERIFICATION_CODE_RESEND_TOO_SOON");
        }

        long dayStart = (now / SECONDS_PER_DAY) * SECONDS_PER_DAY;
        String instanceId = trace.getAuthenticationPluginInstanceId();
        if (challengeRepository.countByPhoneSince(instanceId, phone, dayStart)
                >= config.getMaxPerPhonePerDay()
                || challengeRepository.countSince(instanceId, dayStart) >= config.getDailySendLimit()) {
            throw new AuthenticationPluginException(
                    PluginErrorCode.SMS_SEND_LIMIT_EXCEEDED, "SMS_SEND_LIMIT_EXCEEDED");
        }

        String code = codeGenerator.generate(config.getCodeLength());
        String salt = codeHasher.newSalt();
        SmsCodeChallenge challenge = new SmsCodeChallenge();
        challenge.setTraceId(trace.getTraceId());
        challenge.setAuthenticationPluginInstanceId(instanceId);
        challenge.setPhone(phone);
        challenge.setCodeSalt(salt);
        challenge.setCodeHash(codeHasher.hash(salt, code));
        challenge.setAttempts(0);
        challenge.setCreatedAt(now);
        long codeExpiresAt = now + Math.min(config.getCodeTtlSeconds(), traceTtlSeconds);
        challenge.setExpiresAt(Math.min(codeExpiresAt, trace.getExpiresAt()));
        challenge.setLastSentAt(now);
        challengeRepository.saveOrReplace(challenge);

        try {
            smsCodeSender.send(config, new SmsCodeMessage(
                    phone, code, challenge.getExpiresAt(), trace.getTraceId(),
                    config.renderMessage(code)));
        } catch (RuntimeException e) {
            // 短信未发出时删除刚写入的挑战，避免用户拿到一个永远不会到达的验证码状态。
            challengeRepository.deleteByTraceId(trace.getTraceId());
            if (e instanceof AuthenticationPluginException pluginException) {
                throw pluginException;
            }
            throw new AuthenticationPluginException(PluginErrorCode.SMS_SEND_FAILED, "SMS_SEND_FAILED");
        }
        return config.getResendIntervalSeconds();
    }

    @Override
    public AuthResult verifyCode(VerificationCodeRequest request, AuthTraceView trace) {
        SmsCodePluginConfig config = SmsCodePluginConfig.fromJson(
                request.getAuthenticationPluginInstanceView().getAttributes());

        String phone;
        try {
            phone = phoneNumberNormalizer.normalize(request.getDestination(), config.getPhoneRegion());
        } catch (AuthenticationPluginException e) {
            return AuthResult.failure(PluginErrorCode.INVALID_PHONE_NUMBER,
                    "INVALID_PHONE_NUMBER", AUTHENTICATION_FAILED);
        }

        String code = request.getCode() == null ? "" : request.getCode().trim();
        if (!code.matches("\\d{" + config.getCodeLength() + "}")) {
            return invalidCode();
        }

        Optional<SmsCodeChallenge> existing = challengeRepository.findByTraceId(trace.getTraceId());
        if (existing.isEmpty()) {
            return invalidCode();
        }
        SmsCodeChallenge challenge = existing.get();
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

        if (!phone.equals(challenge.getPhone())) {
            challengeRepository.incrementAttempts(trace.getTraceId(), config.getMaxAttempts(), now);
            return attemptsOrInvalid(trace.getTraceId(), config);
        }
        if (!codeHasher.matches(challenge.getCodeSalt(), code, challenge.getCodeHash())) {
            challengeRepository.incrementAttempts(trace.getTraceId(), config.getMaxAttempts(), now);
            return attemptsOrInvalid(trace.getTraceId(), config);
        }

        Optional<UserAccountView> user = userDirectory.findByPhone(phone);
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
        AuthResult result = AuthResult.success(account.getUsername(), account.getUuid(),
                account.getDisplayName());
        result.setExternalSubject(phone);
        return result;
    }

    private AuthResult attemptsOrInvalid(String traceId, SmsCodePluginConfig config) {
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
}
