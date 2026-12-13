package com.cu.identityhub.plugin.authentication.core.exception;

import com.cu.identityhub.core.exception.ErrorDefinition;

/**
 * 认证插件契约的稳定错误定义。
 * 插件实现可以在自身模块增加私有错误定义，不需要修改宿主映射。
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class AuthenticationPluginErrors {

    /** 通用认证失败。 */
    public static final ErrorDefinition AUTHENTICATION_FAILED =
            new ErrorDefinition("AUTHENTICATION_FAILED", "Authentication failed");
    /** 凭据结构或必填字段非法。 */
    public static final ErrorDefinition INVALID_CREDENTIAL =
            new ErrorDefinition("INVALID_CREDENTIAL", "Invalid authentication credential");
    /** 协议状态无效。 */
    public static final ErrorDefinition INVALID_PROTOCOL_STATE =
            new ErrorDefinition("INVALID_PROTOCOL_STATE", "Authentication state is invalid");
    /** 认证源实例配置非法。 */
    public static final ErrorDefinition INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG =
            new ErrorDefinition("INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG",
                    "Authentication source configuration is invalid");
    /** 用户不存在。 */
    public static final ErrorDefinition USER_NOT_FOUND =
            new ErrorDefinition("USER_NOT_FOUND", "Authentication failed");
    /** 用户被锁定。 */
    public static final ErrorDefinition USER_IS_LOCKED =
            new ErrorDefinition("USER_IS_LOCKED", "Account is locked");
    /** 用户未启用。 */
    public static final ErrorDefinition USER_IS_NOT_ENABLED =
            new ErrorDefinition("USER_IS_NOT_ENABLED", "Account is disabled");
    /** 用户已归档。 */
    public static final ErrorDefinition USER_IS_ARCHIVED =
            new ErrorDefinition("USER_IS_ARCHIVED", "Account is archived");
    /** 密码错误。 */
    public static final ErrorDefinition USER_ERROR_PASSWORD =
            new ErrorDefinition("USER_ERROR_PASSWORD", "Authentication failed");
    /** 密码凭据已停用。 */
    public static final ErrorDefinition USER_CREDENTIAL_DISABLED =
            new ErrorDefinition("USER_CREDENTIAL_DISABLED", "Password login is disabled");
    /** 密码已过期。 */
    public static final ErrorDefinition PASSWORD_EXPIRED =
            new ErrorDefinition("PASSWORD_EXPIRED", "Password has expired");
    /** 验证码错误。 */
    public static final ErrorDefinition VERIFICATION_CODE_INVALID =
            new ErrorDefinition("VERIFICATION_CODE_INVALID", "Verification code is invalid");
    /** 验证码已过期。 */
    public static final ErrorDefinition VERIFICATION_CODE_EXPIRED =
            new ErrorDefinition("VERIFICATION_CODE_EXPIRED", "Verification code has expired");
    /** 验证码尝试次数超限。 */
    public static final ErrorDefinition VERIFICATION_CODE_ATTEMPTS_EXCEEDED =
            new ErrorDefinition("VERIFICATION_CODE_ATTEMPTS_EXCEEDED", "Too many verification attempts");
    /** 验证码重发过于频繁。 */
    public static final ErrorDefinition VERIFICATION_CODE_RESEND_TOO_SOON =
            new ErrorDefinition("VERIFICATION_CODE_RESEND_TOO_SOON", "Verification code was sent too recently");
    /** 验证码发送通道未配置或不可用。 */
    public static final ErrorDefinition NOTIFICATION_CHANNEL_NOT_CONFIGURED =
            new ErrorDefinition("NOTIFICATION_CHANNEL_NOT_CONFIGURED",
                    "Verification code delivery is not configured");
    /** 邮件发送失败。 */
    public static final ErrorDefinition EMAIL_SEND_FAILED =
            new ErrorDefinition("EMAIL_SEND_FAILED", "Failed to send verification email");
    /** 邮箱地址非法。 */
    public static final ErrorDefinition INVALID_EMAIL_ADDRESS =
            new ErrorDefinition("INVALID_EMAIL_ADDRESS", "Invalid email address");
    /** 手机号格式非法。 */
    public static final ErrorDefinition INVALID_PHONE_NUMBER =
            new ErrorDefinition("INVALID_PHONE_NUMBER", "Invalid phone number");
    /** 短信发送失败。 */
    public static final ErrorDefinition SMS_SEND_FAILED =
            new ErrorDefinition("SMS_SEND_FAILED", "Failed to send verification SMS");
    /** 短信发送限额耗尽。 */
    public static final ErrorDefinition SMS_SEND_LIMIT_EXCEEDED =
            new ErrorDefinition("SMS_SEND_LIMIT_EXCEEDED", "SMS send limit exceeded");
    /**
     * 第二步预期账号未绑定可用的验证地址。
     * 与第一步未知地址的静默成功不同：第二步身份已由宿主确认，
     * 不显式失败只会让用户守着一封永不到达的验证码等待，故需稳定错误码让前端明确提示并提供回退。
     */
    public static final ErrorDefinition DESTINATION_NOT_BOUND =
            new ErrorDefinition("DESTINATION_NOT_BOUND",
                    "No bound verification destination for this account");
    /** OIDC Discovery 失败。 */
    public static final ErrorDefinition OIDC_DISCOVERY_FAILED =
            new ErrorDefinition("OIDC_DISCOVERY_FAILED", "OIDC discovery failed");
    /** OIDC JWKS 获取或解析失败。 */
    public static final ErrorDefinition OIDC_JWKS_FAILED =
            new ErrorDefinition("OIDC_JWKS_FAILED", "OIDC JWKS failed");
    /** OIDC 授权码交换失败。 */
    public static final ErrorDefinition OIDC_TOKEN_EXCHANGE_FAILED =
            new ErrorDefinition("OIDC_TOKEN_EXCHANGE_FAILED", "OIDC token exchange failed");
    /** OIDC state 无效或已过期。 */
    public static final ErrorDefinition OIDC_INVALID_STATE =
            new ErrorDefinition("OIDC_INVALID_STATE", "Invalid or expired OIDC state");
    /** OIDC ID Token 校验失败。 */
    public static final ErrorDefinition OIDC_INVALID_ID_TOKEN =
            new ErrorDefinition("OIDC_INVALID_ID_TOKEN", "Invalid OIDC ID token");

    private AuthenticationPluginErrors() {
    }
}
