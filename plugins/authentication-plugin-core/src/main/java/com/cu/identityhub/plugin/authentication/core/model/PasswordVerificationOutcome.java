package com.cu.identityhub.plugin.authentication.core.model;

/**
 * 口令校验结果：由宿主回调给出，插件据此映射为既有认证错误码，不接触密码哈希。
 *
 * @author kewen
 * @since 2026-12-11
 */
public enum PasswordVerificationOutcome {

    /** 口令匹配。 */
    MATCHED,

    /** 口令不匹配。 */
    MISMATCHED,

    /** 凭据不存在或未启用。 */
    CREDENTIAL_UNAVAILABLE,

    /** 口令匹配但密码已过期。 */
    PASSWORD_EXPIRED
}
