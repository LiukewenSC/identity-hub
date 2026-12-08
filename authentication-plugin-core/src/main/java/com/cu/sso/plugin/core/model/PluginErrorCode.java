package com.cu.sso.plugin.core.model;

/**
 * 插件失败语义：插件只表达"哪一类失败"，具体对外错误码由宿主映射，
 * 使插件不需要引用宿主的错误码枚举。
 *
 * @author kewen
 * @since 2026-12-06
 */
public enum PluginErrorCode {

    /** 协议状态校验失败，例如回调 state 与浏览器绑定不符、协议上下文缺失或过期。 */
    INVALID_PROTOCOL_STATE("INVALID_PROTOCOL_STATE"),

    /** 认证源实例的插件私有配置缺失或非法。 */
    INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG("INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG"),

    /** 认证未通过，包括用户在 IdP 侧拒绝与上游协议交互失败。 */
    AUTHENTICATION_FAILED("AUTHENTICATION_FAILED"),

    /** 验证码不正确。 */
    VERIFICATION_CODE_INVALID("VERIFICATION_CODE_INVALID"),

    /** 验证码已过期。 */
    VERIFICATION_CODE_EXPIRED("VERIFICATION_CODE_EXPIRED"),

    /** 验证码错误尝试次数超限。 */
    VERIFICATION_CODE_ATTEMPTS_EXCEEDED("VERIFICATION_CODE_ATTEMPTS_EXCEEDED"),

    /** 验证码重发过于频繁。 */
    VERIFICATION_CODE_RESEND_TOO_SOON("VERIFICATION_CODE_RESEND_TOO_SOON"),

    /** 验证码邮件发送失败。 */
    EMAIL_SEND_FAILED("EMAIL_SEND_FAILED"),

    /** 邮箱地址格式非法。 */
    INVALID_EMAIL_ADDRESS("INVALID_EMAIL_ADDRESS"),

    /** 统一凭据认证的类型或必填字段非法。 */
    INVALID_CREDENTIAL("INVALID_CREDENTIAL"),

    /** 手机号格式非法。 */
    INVALID_PHONE_NUMBER("INVALID_PHONE_NUMBER"),

    /** 短信发送失败。 */
    SMS_SEND_FAILED("SMS_SEND_FAILED"),

    /** 短信发送限额耗尽。 */
    SMS_SEND_LIMIT_EXCEEDED("SMS_SEND_LIMIT_EXCEEDED");

    /** 未显式指定对外错误码时的默认取值。 */
    private final String defaultCode;

    PluginErrorCode(String defaultCode) {
        this.defaultCode = defaultCode;
    }

    public String getDefaultCode() {
        return defaultCode;
    }
}
