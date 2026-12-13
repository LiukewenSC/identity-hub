package com.cu.identityhub.host.authentication.internal.service;

import com.cu.identityhub.host.userdirectory.PasswordCredentialManager;
import com.cu.identityhub.host.userdirectory.PasswordVerificationResult;
import com.cu.identityhub.plugin.authentication.core.host.PasswordVerifier;
import com.cu.identityhub.plugin.authentication.core.model.PasswordVerificationOutcome;

/**
 * 口令校验回调适配器：委托用户目录的密码凭据管理器校验，哈希不离开用户目录边界。
 *
 * @author kewen
 * @since 2026-12-11
 */
public class PasswordVerifierAdapter implements PasswordVerifier {

    /** 密码凭据管理器。 */
    private final PasswordCredentialManager passwordCredentialManager;

    /**
     * 构造适配器。
     *
     * @param passwordCredentialManager 密码凭据管理器
     */
    public PasswordVerifierAdapter(PasswordCredentialManager passwordCredentialManager) {
        this.passwordCredentialManager = passwordCredentialManager;
    }

    @Override
    public PasswordVerificationOutcome verify(long userId, String password) {
        PasswordVerificationResult result = passwordCredentialManager.verifyPassword(userId, password);
        return switch (result) {
            case MATCHED -> PasswordVerificationOutcome.MATCHED;
            case MISMATCHED -> PasswordVerificationOutcome.MISMATCHED;
            case CREDENTIAL_UNAVAILABLE -> PasswordVerificationOutcome.CREDENTIAL_UNAVAILABLE;
            case PASSWORD_EXPIRED -> PasswordVerificationOutcome.PASSWORD_EXPIRED;
        };
    }
}
