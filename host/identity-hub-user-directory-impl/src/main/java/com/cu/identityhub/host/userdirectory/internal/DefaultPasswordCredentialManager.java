package com.cu.identityhub.host.userdirectory.internal;

import com.cu.identityhub.host.userdirectory.PasswordCredential;
import com.cu.identityhub.host.userdirectory.PasswordCredentialManager;
import com.cu.identityhub.host.userdirectory.PasswordVerificationResult;
import com.cu.identityhub.host.userdirectory.internal.repository.PasswordCredentialRepository;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 密码凭据写入的默认实现：密码只以哈希形式落库，
 * 通过仓储接口写入，不接触 MyBatis 实体或 Mapper。
 *
 * @author kewen
 * @since 2026-12-08
 */
public final class DefaultPasswordCredentialManager implements PasswordCredentialManager {

    /** 密码凭据仓储。 */
    private final PasswordCredentialRepository credentialRepository;

    /** 密码编码器，只接收并输出哈希。 */
    private final PasswordEncoder passwordEncoder;

    public DefaultPasswordCredentialManager(PasswordCredentialRepository credentialRepository,
                                            PasswordEncoder passwordEncoder) {
        this.credentialRepository = credentialRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void setPassword(long userId, String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalArgumentException("password must not be blank");
        }
        requireUser(userId);
        credentialRepository.upsertPassword(userId, passwordEncoder.encode(rawPassword));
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
        return PasswordVerificationResult.MATCHED;
    }

    /** 新表没有外键，写入凭据前必须显式确认用户存在。 */
    private void requireUser(long userId) {
        if (!credentialRepository.userExists(userId)) {
            throw new IllegalArgumentException("user not found");
        }
    }
}
