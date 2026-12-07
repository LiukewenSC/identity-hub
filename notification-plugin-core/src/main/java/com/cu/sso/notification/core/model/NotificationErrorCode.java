package com.cu.sso.notification.core.model;

/**
 * 通知插件失败语义：插件只表达"哪一类失败"，具体对外错误码由宿主映射，
 * 使插件不需要引用宿主的错误码枚举。
 *
 * @author kewen
 * @since 2026-12-07
 */
public enum NotificationErrorCode {

    /** 通知源实例的插件私有配置缺失或非法。 */
    INVALID_CONFIG("INVALID_NOTIFICATION_SOURCE_CONFIG"),

    /** 收件人不符合渠道格式。 */
    INVALID_RECIPIENT("INVALID_NOTIFICATION_RECIPIENT"),

    /** 发送通道失败，包括网络、认证、超时和提供方拒绝。 */
    SEND_FAILED("NOTIFICATION_SEND_FAILED");

    /** 未显式指定对外错误码时的默认取值。 */
    private final String defaultCode;

    NotificationErrorCode(String defaultCode) {
        this.defaultCode = defaultCode;
    }

    public String getDefaultCode() {
        return defaultCode;
    }
}
