package com.cu.sso.server.admin.pluginconfig;

/**
 * 插件配置字段级校验错误：只携带字段键与错误类型，绝不携带提交值。
 * @author kewen
 * @since 2026-12-07
 */
public class PluginConfigValidationException extends RuntimeException {

    /** 出错字段键。 */
    private final String field;

    /** 稳定错误类型。 */
    private final String error;

    public PluginConfigValidationException(String field, String error) {
        super(field + ": " + error);
        this.field = field;
        this.error = error;
    }

    public String getField() {
        return field;
    }

    public String getError() {
        return error;
    }
}
