package com.cu.sso.plugin.core.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 渠道无关的认证凭据：{@code type} 标识凭据类型，{@code values} 保存该类型的字段。
 * 插件负责解释字段含义与校验必填项，宿主不感知具体凭据形状。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class AuthCredential {

    /** 密码凭据类型。 */
    public static final String TYPE_PASSWORD = "password";

    /** 验证码凭据类型。 */
    public static final String TYPE_VERIFICATION_CODE = "verification_code";

    /** 凭据类型。 */
    private final String type;

    /** 凭据字段；允许 null 值，由插件负责校验。 */
    private final Map<String, String> values;

    public AuthCredential(String type, Map<String, String> values) {
        this.type = type;
        this.values = values == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    public String getType() {
        return type;
    }

    public Map<String, String> getValues() {
        return values;
    }

    /** 读取凭据字段；不存在返回 null。 */
    public String value(String key) {
        return values.get(key);
    }

    /** 构造密码凭据。 */
    public static AuthCredential password(String username, String password) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("username", username);
        values.put("password", password);
        return new AuthCredential(TYPE_PASSWORD, values);
    }

    /** 构造验证码凭据。 */
    public static AuthCredential verificationCode(String destination, String code) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("destination", destination);
        values.put("code", code);
        return new AuthCredential(TYPE_VERIFICATION_CODE, values);
    }
}
