package com.cu.identityhub.plugin.authentication.smscode;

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

    /** 发送失败诊断日志；不记录手机号、验证码或消息正文。 */
    private static final Logger log = LoggerFactory.getLogger(SmsCodePlugin.class);

    private static final int FALLBACK_TRACE_TTL_SECONDS = 3600;
    private static final long SECONDS_PER_DAY = 86400L;

    private final LocalAccountLookup accountLookup;
    private final AuthenticationFailureRecorder failureRecorder;
    private final SmsCodeChallengeStore challengeStore;
    private final SmsCodeGenerator codeGenerator;
    private final SmsCodeHasher codeHasher;
    private final SmsCodeSender smsCodeSender;
    private final PhoneNumberNormalizer phoneNumberNormalizer;
    private final Clock clock;

    private int traceTtlSeconds = FALLBACK_TRACE_TTL_SECONDS;

    public SmsCodePlugin(LocalAccountLookup accountLookup,
                         AuthenticationFailureRecorder failureRecorder,
                         SmsCodeChallengeStore challengeStore,
                         SmsCodeGenerator codeGenerator,
                         SmsCodeHasher codeHasher,
                         SmsCodeSender smsCodeSender,
                         PhoneNumberNormalizer phoneNumberNormalizer) {
        this(accountLookup, failureRecorder, challengeStore, codeGenerator, codeHasher, smsCodeSender,
                phoneNumberNormalizer, Clock.systemUTC());
    }

    public SmsCodePlugin(LocalAccountLookup accountLookup,
                         AuthenticationFailureRecorder failureRecorder,
                         SmsCodeChallengeStore challengeStore,
                         SmsCodeGenerator codeGenerator,
                         SmsCodeHasher codeHasher,
                         SmsCodeSender smsCodeSender,
                         PhoneNumberNormalizer phoneNumberNormalizer,
                         Clock clock) {
        this.accountLookup = accountLookup;
        this.failureRecorder = failureRecorder;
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
                + "&authenticationPluginInstanceId=" + instanceView.authenticationPluginInstanceId();
    }

    @Override
    public boolean supportFirstAuth() {
        return true;
    }

    @Override
    public boolean supportSecondAuth() {
        // 短信持有因子与密码知识因子不同，天然适合作为第二步；
        // 第二步发码只认预期账号的绑定号码，声明支持不改变第一步的按输入地址定位逻辑。
        return true;
    }

    @Override
    public int sendCode(SendVerificationCodeRequest request, AuthTraceView trace) {
        SmsCodePluginConfig config = SmsCodePluginConfig.fromJson(
                request.authenticationPluginInstanceView().attributes());

        LocalAccountView account;
        String phone;
        if (trace.expectedUserId() != null) {
            // 第二步身份已由第一步确认，发码对象只能取该账号的绑定号码：
            // 按预期数字 ID 现查而不是信任请求传入地址，是为了防止持第一步凭据的人
            // 把验证码重定向到自己控制的号码；查不到绑定号码必须显式失败，
            // 不能沿用第一步未知地址的静默成功，否则用户会等待一条永不到达的短信。
            Optional<LocalAccountView> expected = accountLookup.findById(trace.expectedUserId());
            if (expected.isEmpty() || expected.get().phone() == null || expected.get().phone().isBlank()) {
                throw AuthenticationException.failed(AuthenticationPluginErrors.DESTINATION_NOT_BOUND);
            }
            account = expected.get();
            if (!isAccountUsable(account)) {
                throw AuthenticationException.failed(accountStatusError(account));
            }
            phone = phoneNumberNormalizer.normalize(account.phone(), config.getPhoneRegion());
        } else {
            phone = phoneNumberNormalizer.normalize(request.destination(), config.getPhoneRegion());

            Optional<LocalAccountView> user = accountLookup.findByPhone(phone);
            if (user.isEmpty()) {
                // 未知手机号统一按成功处理，避免通过发送接口枚举本地账号。
                return config.getResendIntervalSeconds();
            }
            account = user.get();
            if (!isAccountUsable(account)) {
                throw AuthenticationException.failed(accountStatusError(account));
            }
        }

        long now = Instant.now(clock).getEpochSecond();
        Optional<SmsCodeChallenge> existing = challengeStore.findByTraceId(trace.traceId());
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
        String instanceId = trace.authenticationPluginInstanceId();
        if (challengeStore.countByPhoneSince(instanceId, phone, dayStart)
                >= config.getMaxPerPhonePerDay()
                || challengeStore.countSince(instanceId, dayStart) >= config.getDailySendLimit()) {
            throw AuthenticationException.invalidRequest(
                    AuthenticationPluginErrors.SMS_SEND_LIMIT_EXCEEDED);
        }

        String code = codeGenerator.generate(config.getCodeLength());
        String salt = codeHasher.newSalt();
        SmsCodeChallenge challenge = new SmsCodeChallenge();
        challenge.setTraceId(trace.traceId());
        challenge.setAuthenticationPluginInstanceId(instanceId);
        challenge.setPhone(phone);
        challenge.setCodeSalt(salt);
        challenge.setCodeHash(codeHasher.hash(salt, code));
        challenge.setAttempts(0);
        challenge.setCreatedAt(now);
        long codeExpiresAt = now + Math.min(config.getCodeTtlSeconds(), traceTtlSeconds);
        challenge.setExpiresAt(Math.min(codeExpiresAt, trace.expiresAt()));
        challenge.setLastSentAt(now);
        challengeStore.saveOrReplace(challenge);

        try {
            smsCodeSender.send(config, new SmsCodeMessage(
                    phone, code, challenge.getExpiresAt(), trace.traceId(),
                    config.renderMessage(code)));
        } catch (RuntimeException e) {
            // 短信未发出时删除刚写入的挑战，避免用户拿到一个永远不会到达的验证码状态。
            challengeStore.deleteByTraceId(trace.traceId());
            if (e instanceof AuthenticationException authenticationException) {
                throw authenticationException;
            }
            log.warn("SMS verification code send failed: exception={}",
                    e.getClass().getSimpleName());
            throw AuthenticationException.channelFailure(AuthenticationPluginErrors.SMS_SEND_FAILED);
        }
        challengeStore.recordSend(instanceId, phone, now);
        return config.getResendIntervalSeconds();
    }

    @Override
    public AuthResult verifyCode(VerifyVerificationCodeRequest request, AuthTraceView trace) {
        SmsCodePluginConfig config = SmsCodePluginConfig.fromJson(
                request.authenticationPluginInstanceView().attributes());

        // 第二步没有用户输入的地址：号码在发码时已固化进挑战，校验阶段直接取快照，
        // 不再要求用户重复提交，也不能拿客户端可能篡改的地址去比对，
        // 否则持第一步凭据的人可以把第二步校验引向自己控制的号码。null 在此表示"下方取快照"。
        String phone = trace.expectedUserId() != null ? null
                : phoneNumberNormalizer.normalize(request.destination(), config.getPhoneRegion());

        String code = request.code().trim();
        if (!code.matches("\\d{" + config.getCodeLength() + "}")) {
            throw invalidCode();
        }

        Optional<SmsCodeChallenge> existing = challengeStore.findByTraceId(trace.traceId());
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

        if (phone == null) {
            // 第二步以发码时固化的号码为校验基准：它才是验证码真正发往的地址，
            // 校验前的任何账号资料变化都不应改变本次挑战的校验对象。
            phone = challenge.getPhone();
        }

        if (!phone.equals(challenge.getPhone())) {
            challengeStore.incrementAttempts(trace.traceId(), config.getMaxAttempts(), now);
            reportFailureByPhone(phone);
            throw attemptsOrInvalid(trace.traceId(), config);
        }
        if (!codeHasher.matches(challenge.getCodeSalt(), code, challenge.getCodeHash())) {
            challengeStore.incrementAttempts(trace.traceId(), config.getMaxAttempts(), now);
            reportFailureByPhone(phone);
            throw attemptsOrInvalid(trace.traceId(), config);
        }

        Optional<LocalAccountView> user = accountLookup.findByPhone(phone);
        if (user.isEmpty()) {
            throw invalidCode();
        }
        LocalAccountView account = user.get();
        if (!isAccountUsable(account)) {
            throw AuthenticationException.failed(accountStatusError(account));
        }

        if (trace.expectedUserId() != null && account.userId() != trace.expectedUserId()) {
            // 绑定号码解出的账号已不是预期身份（例如号码在两步之间被转绑时）：
            // 第二步不能算到错误用户头上。拒绝且不消费验证码，
            // 与账号状态变化时的既有处理一致，避免一次校验烧掉用户尚可纠正的挑战。
            throw invalidCode();
        }

        if (challengeStore.consume(trace.traceId(), now) != 1) {
            throw invalidCode();
        }
        return AuthResult.success(account.username(), account.userId(),
                account.employeeNo(), account.displayName(), phone);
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

    /** 验证码不匹配时按手机号补查用户并上报失败；查不到人则本次不计数。 */
    private void reportFailureByPhone(String phone) {
        accountLookup.findByPhone(phone).ifPresent(user -> failureRecorder.recordFailure(user.userId()));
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
}
