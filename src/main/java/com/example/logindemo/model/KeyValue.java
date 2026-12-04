package com.example.logindemo.model;

/**
 * 通用键值对，用于 sp_code 载荷与 CSRD 的 query/form 参数。
 *
 * @author kewen
 * @since 2026-09-25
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

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value;
    }
}
