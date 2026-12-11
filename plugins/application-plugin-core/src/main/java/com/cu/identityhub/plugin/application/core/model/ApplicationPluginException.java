package com.cu.identityhub.plugin.application.core.model;

/**
 * 应用插件抛出的契约异常。宿主按 {@link ApplicationPluginErrorCode} 与对外
 * wire code 把它映射为统一错误响应，插件本身不得引用宿主的异常与错误码类型。
 * 消息不得包含授权码、令牌、state、nonce、客户端密钥等协议材料。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class ApplicationPluginException extends RuntimeException {

    /** 失败的契约语义分类。 */
    private final ApplicationPluginErrorCode errorCode;

    /** 对外错误码；插件可指定协议专有的稳定取值。 */
    private final String wireCode;

    /** 按契约分类抛出，对外错误码取该分类默认值。 */
    public ApplicationPluginException(ApplicationPluginErrorCode errorCode) {
        this(errorCode, errorCode.getDefaultCode(), null);
    }

    /** 按契约分类与对外错误码抛出。 */
    public ApplicationPluginException(ApplicationPluginErrorCode errorCode, String wireCode) {
        this(errorCode, wireCode, null);
    }

    /** 按契约分类、对外错误码与提示语抛出。 */
    public ApplicationPluginException(ApplicationPluginErrorCode errorCode, String wireCode, String message) {
        super(message == null ? errorCode.getDefaultCode() : message);
        this.errorCode = errorCode;
        this.wireCode = wireCode == null ? errorCode.getDefaultCode() : wireCode;
    }

    public ApplicationPluginErrorCode getErrorCode() {
        return errorCode;
    }

    public String getWireCode() {
        return wireCode;
    }
}
