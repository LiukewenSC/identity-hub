package com.cu.sso.plugin.core.model;

/**
 * 插件抛出的契约异常。宿主按 {@link PluginErrorCode} 与对外错误码把它映射为
 * 统一业务错误，插件本身不得引用宿主的异常与错误码类型。
 * 消息不得包含授权码、令牌、state、nonce、客户端密钥等协议材料。
 *
 * @author kewen
 * @since 2026-12-06
 */
public class AuthenticationPluginException extends RuntimeException {

    /** 失败的契约语义分类。 */
    private final PluginErrorCode errorCode;

    /** 对外错误码；插件可指定协议专有的稳定取值。 */
    private final String wireCode;

    /** 按契约分类抛出，对外错误码取该分类默认值。 */
    public AuthenticationPluginException(PluginErrorCode errorCode) {
        this(errorCode, errorCode.getDefaultCode(), null);
    }

    /** 按契约分类与对外错误码抛出。 */
    public AuthenticationPluginException(PluginErrorCode errorCode, String wireCode) {
        this(errorCode, wireCode, null);
    }

    /** 按契约分类、对外错误码与提示语抛出。 */
    public AuthenticationPluginException(PluginErrorCode errorCode, String wireCode, String message) {
        super(message == null ? errorCode.getDefaultCode() : message);
        this.errorCode = errorCode;
        this.wireCode = wireCode == null ? errorCode.getDefaultCode() : wireCode;
    }

    public PluginErrorCode getErrorCode() {
        return errorCode;
    }

    public String getWireCode() {
        return wireCode;
    }
}
