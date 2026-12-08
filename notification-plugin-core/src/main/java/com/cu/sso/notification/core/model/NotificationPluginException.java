package com.cu.sso.notification.core.model;

/**
 * 通知插件抛出的契约异常。宿主按 {@link NotificationErrorCode} 映射为统一业务错误，
 * 插件本身不得引用宿主的异常与错误码类型。
 *
 * <p>异常消息不得包含收件人明文、消息正文、SMTP 主机、用户名、密码、
 * 短信 provider 密钥或提供方原始响应。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public class NotificationPluginException extends RuntimeException {

    /** 失败的契约语义分类。 */
    private final NotificationErrorCode errorCode;

    /** 对外错误码；插件可指定渠道专有的稳定取值。 */
    private final String wireCode;

    /**
     * 按契约分类抛出，对外错误码取该分类默认值。
     *
     * @param errorCode 契约错误分类
     */
    public NotificationPluginException(NotificationErrorCode errorCode) {
        this(errorCode, errorCode.getDefaultCode(), null);
    }

    /**
     * 按契约分类与提示语抛出，对外错误码取该分类默认值。
     *
     * @param errorCode 契约错误分类
     * @param message   提示语；不得包含敏感信息
     */
    public NotificationPluginException(NotificationErrorCode errorCode, String message) {
        this(errorCode, errorCode.getDefaultCode(), message);
    }

    /**
     * 按契约分类、对外错误码与提示语抛出。
     *
     * @param errorCode 契约错误分类
     * @param wireCode  对外错误码
     * @param message   提示语；不得包含敏感信息
     */
    public NotificationPluginException(NotificationErrorCode errorCode, String wireCode, String message) {
        super(message == null ? errorCode.getDefaultCode() : message);
        this.errorCode = errorCode;
        this.wireCode = wireCode == null ? errorCode.getDefaultCode() : wireCode;
    }

    public NotificationErrorCode getErrorCode() {
        return errorCode;
    }

    public String getWireCode() {
        return wireCode;
    }
}
