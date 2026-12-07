package com.cu.sso.application.core.model;

/**
 * 通用键值对，用于授权参数与 CSRD 的 query/form 参数。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class KeyValue {

    /** 参数名。 */
    private String key;

    /** 参数值。 */
    private String value;

    public KeyValue() {
    }

    public KeyValue(String key, String value) {
        this.key = key;
        this.value = value;
    }

    /** 返回参数名。 */
    public String getKey() {
        return key;
    }

    /** 设置参数名。 */
    public void setKey(String key) {
        this.key = key;
    }

    /** 返回参数值。 */
    public String getValue() {
        return value;
    }

    /** 设置参数值。 */
    public void setValue(String value) {
        this.value = value;
    }
}
