package com.cu.sso.plugin.sms;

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
import java.util.Optional;

/**
 * 短信验证码插件：通过用户目录按手机号定位本地账号，发送一次性验证码，
 * 校验成功后返回身份。认证轨迹的核验与回填由宿主独占。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SmsCodePlugin implements VerificationCodeAuthenticationPlugin {

    /** 插件类型 ID。 */
    public static final String SYSTEM_PLUGIN_SMS_CODE = "system_plugin_sms_code";

    private static final int FALLBACK_TRACE_TTL_SECONDS = 3600;
    private static final long SECONDS_PER_DAY = 86400L;

    private final UserDirectory userDirectory;
    private final SmsCodeChallengeStore challengeStore;
    private final SmsCodeGenerator codeGenerator;
    private final SmsCodeHasher codeHasher;
    private final SmsCodeSender smsCodeSender;
    private final PhoneNumberNormalizer phoneNumberNormalizer;
    private final Clock clock;

    private int traceTtlSeconds = FALLBACK_TRACE_TTL_SECONDS;

    public SmsCodePlugin(UserDirectory userDirectory,
                         SmsCodeChallengeStore challengeStore,
                         SmsCodeGenerator codeGenerator,
                         SmsCodeHasher codeHasher,
                         SmsCodeSender smsCodeSender,
                         PhoneNumberNormalizer phoneNumberNormalizer) {
        this(userDirectory, challengeStore, codeGenerator, codeHasher, smsCodeSender,
                phoneNumberNormalizer, Clock.systemUTC());
    }

    public SmsCodePlugin(UserDirectory userDirectory,
                         SmsCodeChallengeStore challengeStore,
                         SmsCodeGenerator codeGenerator,
                         SmsCodeHasher codeHasher,
                         SmsCodeSender smsCodeSender,
                         PhoneNumberNormalizer phoneNumberNormalizer,
                         Clock clock) {
        this.userDirectory = userDirectory;
        this.challengeStore = challengeStore;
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
    }

    @Override
    public String authenticationPluginId() {
        return SYSTEM_PLUGIN_SMS_CODE;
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

        Optional<UserView> user = userDirectory.findByPhone(phone);
        if (user.isEmpty()) {
            // 未知手机号统一按成功处理，避免通过发送接口枚举本地账号。
            return config.getResendIntervalSeconds();
        }
        UserView account = user.get();
        if (!isAccountUsable(account)) {
            throw AuthenticationException.failed(accountStatusError(account));
        }

        long now = Instant.now(clock).getEpochSecond();
        Optional<SmsCodeChallenge> existing = challengeStore.findByTraceId(trace.getTraceId());
        if (existing.isPresent()
                && existing.get().getLastSentAt() + config.getResendIntervalSeconds() > now) {
            throw AuthenticationException.invalidRequest(
                    AuthenticationPluginErrors.VERIFICATION_CODE_RESEND_TOO_SOON);
        }

        long latestSentAt = challengeStore.latestSentAtByPhone(phone);
        if (latestSentAt + config.getPhoneResendIntervalSeconds() > now) {
            throw AuthenticationException.invalidRequest(
                    AuthenticationPluginErrors.VERIFICATION_CODE_RESEND_TOO_SOON);
        }

        long dayStart = (now / SECONDS_PER_DAY) * SECONDS_PER_DAY;
        String instanceId = trace.getAuthenticationPluginInstanceId();
        if (challengeStore.countByPhoneSince(instanceId, phone, dayStart)
                >= config.getMaxPerPhonePerDay()
                || challengeStore.countSince(instanceId, dayStart) >= config.getDailySendLimit()) {
            throw AuthenticationException.invalidRequest(
                    AuthenticationPluginErrors.SMS_SEND_LIMIT_EXCEEDED);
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
        challengeStore.saveOrReplace(challenge);

        try {
            smsCodeSender.send(config, new SmsCodeMessage(
                    phone, code, challenge.getExpiresAt(), trace.getTraceId(),
                    config.renderMessage(code)));
        } catch (RuntimeException e) {
            // 短信未发出时删除刚写入的挑战，避免用户拿到一个永远不会到达的验证码状态。
            challengeStore.deleteByTraceId(trace.getTraceId());
            if (e instanceof AuthenticationException authenticationException) {
                throw authenticationException;
            }
            throw AuthenticationException.channelFailure(AuthenticationPluginErrors.SMS_SEND_FAILED);
        }
        challengeStore.recordSend(instanceId, phone, now);
        return config.getResendIntervalSeconds();
    }

    @Override
    public AuthResult verifyCode(VerificationCodeRequest request, AuthTraceView trace) {
        SmsCodePluginConfig config = SmsCodePluginConfig.fromJson(
                request.getAuthenticationPluginInstanceView().getAttributes());

        String phone = phoneNumberNormalizer.normalize(request.getDestination(), config.getPhoneRegion());

        String code = request.getCode() == null ? "" : request.getCode().trim();
        if (!code.matches("\\d{" + config.getCodeLength() + "}")) {
            throw invalidCode();
        }

        Optional<SmsCodeChallenge> existing = challengeStore.findByTraceId(trace.getTraceId());
        if (existing.isEmpty()) {
            throw invalidCode();
        }
        SmsCodeChallenge challenge = existing.get();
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

        if (!phone.equals(challenge.getPhone())) {
            challengeStore.incrementAttempts(trace.getTraceId(), config.getMaxAttempts(), now);
            throw attemptsOrInvalid(trace.getTraceId(), config);
        }
        if (!codeHasher.matches(challenge.getCodeSalt(), code, challenge.getCodeHash())) {
            challengeStore.incrementAttempts(trace.getTraceId(), config.getMaxAttempts(), now);
            throw attemptsOrInvalid(trace.getTraceId(), config);
        }

        Optional<UserView> user = userDirectory.findByPhone(phone);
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
        result.setExternalSubject(phone);
        return result;
    }

    private AuthenticationException attemptsOrInvalid(String traceId, SmsCodePluginConfig config) {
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
}
