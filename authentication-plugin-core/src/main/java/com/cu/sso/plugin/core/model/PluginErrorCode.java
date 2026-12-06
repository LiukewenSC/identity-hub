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
    AUTHENTICATION_FAILED("AUTHENTICATION_FAILED");

    /** 未显式指定对外错误码时的默认取值。 */
    private final String defaultCode;

    PluginErrorCode(String defaultCode) {
        this.defaultCode = defaultCode;
    }

    public String getDefaultCode() {
        return defaultCode;
    }
}
