package com.cu.identityhub.host.userdirectory;

/**
 * 口令校验结论：凭据缺失/未启用与口令不匹配分别表达，密码哈希不出用户目录边界。
 *
 * @author kewen
 * @since 2026-12-11
 */
public enum PasswordVerificationResult {

    /** 口令匹配。 */
    MATCHED,

    /** 口令不匹配。 */
    MISMATCHED,

    /** 凭据不存在或未启用。 */
    CREDENTIAL_UNAVAILABLE,

    /** 口令匹配但密码已过期。 */
    PASSWORD_EXPIRED
}
