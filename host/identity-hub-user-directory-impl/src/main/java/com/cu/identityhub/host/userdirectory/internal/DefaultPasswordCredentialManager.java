package com.cu.identityhub.host.userdirectory.internal;

import com.cu.identityhub.host.userdirectory.PasswordCredential;
import com.cu.identityhub.host.userdirectory.PasswordCredentialManager;
import com.cu.identityhub.host.userdirectory.PasswordVerificationResult;
import com.cu.identityhub.host.userdirectory.UserDirectoryErrors;
import com.cu.identityhub.host.userdirectory.UserDirectoryException;
import com.cu.identityhub.host.userdirectory.UserPolicy;
import com.cu.identityhub.host.userdirectory.UserPolicyService;
import com.cu.identityhub.host.userdirectory.internal.repository.PasswordCredentialRepository;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.regex.Pattern;

/**
 * 密码凭据写入的默认实现：所有设密入口统一在此执行强度策略与过期计算，
 * 密码只以哈希形式落库；口令校验在哈希匹配后追加过期判定，
 * 三类失败各归其位，不匹配的口令永不泄露过期状态。
 *
 * @author kewen
 * @since 2026-12-08
 */
public final class DefaultPasswordCredentialManager implements PasswordCredentialManager {

    /** 口令明文长度上限，与策略正则匹配成本绑定，避免超长输入拖慢校验。 */
    private static final int MAX_PASSWORD_LENGTH = 256;

    /** 一天的秒数，用于有效期天数换算。 */
    private static final long SECONDS_PER_DAY = 86400L;

    /** 密码凭据仓储。 */
    private final PasswordCredentialRepository credentialRepository;

    /** 密码编码器，只接收并输出哈希。 */
    private final PasswordEncoder passwordEncoder;

    /** 用户策略服务，提供强度表达式与有效期天数。 */
    private final UserPolicyService userPolicyService;

    public DefaultPasswordCredentialManager(PasswordCredentialRepository credentialRepository,
                                            PasswordEncoder passwordEncoder,
                                            UserPolicyService userPolicyService) {
        this.credentialRepository = credentialRepository;
        this.passwordEncoder = passwordEncoder;
        this.userPolicyService = userPolicyService;
    }

    @Override
    public void setPassword(long userId, String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalArgumentException("password must not be blank");
        }
        requireUser(userId);
        UserPolicy policy = userPolicyService.getPolicy();
        requireCompliant(rawPassword, policy);
        Long expiredTime = policy.passwordValidityDays() > 0
                ? Instant.now().getEpochSecond() + policy.passwordValidityDays() * SECONDS_PER_DAY
                : null;
        credentialRepository.upsertPassword(userId, passwordEncoder.encode(rawPassword), expiredTime);
    }

    @Override
    public void setEnabled(long userId, boolean enabled) {
        requireUser(userId);
        credentialRepository.upsertEnabled(userId, enabled);
    }

    @Override
    public PasswordVerificationResult verifyPassword(long userId, String rawPassword) {
        PasswordCredential credential = credentialRepository.findByUserId(userId).orElse(null);
        if (credential == null || !credential.isEnabled()) {
            return PasswordVerificationResult.CREDENTIAL_UNAVAILABLE;
        }
        if (rawPassword == null || !passwordEncoder.matches(rawPassword, credential.getPasswordHash())) {
            return PasswordVerificationResult.MISMATCHED;
        }
        // 先验密后判过期：口令错误时永不暴露过期状态，避免过期时间成为登录探测的预言机。
        Long expiredTime = credential.getPasswordExpiredTime();
        if (expiredTime != null && expiredTime < Instant.now().getEpochSecond()) {
            return PasswordVerificationResult.PASSWORD_EXPIRED;
        }
        return PasswordVerificationResult.MATCHED;
    }

    /** 强度校验：表达式由策略持有，这里只做全匹配；不合规只回通用策略错误，不回显口令内容。 */
    private void requireCompliant(String rawPassword, UserPolicy policy) {
        if (rawPassword.length() > MAX_PASSWORD_LENGTH
                || !Pattern.compile(policy.passwordRegex()).matcher(rawPassword).matches()) {
            throw new UserDirectoryException(UserDirectoryErrors.PASSWORD_POLICY_VIOLATION,
                    "password", "PASSWORD_POLICY_VIOLATION");
        }
    }

    /** 新表没有外键，写入凭据前必须显式确认用户存在。 */
    private void requireUser(long userId) {
        if (!credentialRepository.userExists(userId)) {
            throw new IllegalArgumentException("user not found");
        }
    }
}
