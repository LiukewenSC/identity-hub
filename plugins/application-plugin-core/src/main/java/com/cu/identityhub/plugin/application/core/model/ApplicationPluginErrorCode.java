package com.cu.identityhub.plugin.application.core.model;

/**
 * 应用插件失败语义：插件只表达"哪一类失败"，具体对外错误码由宿主映射，
 * 使插件不需要引用宿主的错误码枚举。
 *
 * @author kewen
 * @since 2026-12-07
 */
public enum ApplicationPluginErrorCode {

    /** 协议状态校验失败，例如授权请求参数缺失或应用键无法解析。 */
    INVALID_PROTOCOL_STATE("INVALID_PROTOCOL_STATE"),

    /** 应用实例的插件私有配置缺失或非法。 */
    INVALID_APPLICATION_CONFIG("INVALID_APPLICATION_CONFIG"),

    /** 授权请求参数缺失或格式非法。 */
    INVALID_AUTHORIZATION_REQUEST("INVALID_AUTHORIZATION_REQUEST"),

    /** 回调地址未登记或与协议要求不一致。 */
    INVALID_REDIRECT_URI("INVALID_REDIRECT_URI"),

    /** 不支持的 response_type 或其他协议能力。 */
    UNSUPPORTED_RESPONSE_TYPE("UNSUPPORTED_RESPONSE_TYPE"),

    /** 用户或上游拒绝授权。 */
    ACCESS_DENIED("ACCESS_DENIED"),

    /** 客户端认证失败。 */
    INVALID_CLIENT("INVALID_CLIENT"),

    /** 插件不支持登出（未实现登出解析契约时使用）。 */
    UNSUPPORTED_LOGOUT("UNSUPPORTED_LOGOUT");

    /** 未显式指定对外错误码时的默认取值。 */
    private final String defaultCode;

    ApplicationPluginErrorCode(String defaultCode) {
        this.defaultCode = defaultCode;
    }

    public String getDefaultCode() {
        return defaultCode;
    }
}
