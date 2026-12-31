package com.cu.identityhub.plugin.authentication.core.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 渠道无关的认证凭据：{@code type} 标识凭据类型，{@code values} 承载类型特定的字段（如密码、验证码）。
 * 具体字段语义由插件定义，宿主不解释。
 *
 * @param type   凭据类型
 * @param values 凭据字段键值对，不可变
 * @author kewen
 * @since 2026-12-07
 */
public record AuthCredential(String type, Map<String, String> values) {

    /** 密码凭据类型。 */
    public static final String TYPE_PASSWORD = "password";

    /** 验证码凭据类型。 */
    public static final String TYPE_VERIFICATION_CODE = "verification_code";

    public AuthCredential {
        values = values == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    /**
     * 读取凭据字段；不存在时返回 null。
     *
     * @param key 字段名
     * @return 字段值
     */
    public String value(String key) {
        return values.get(key);
    }

    /** 构造密码凭据（仅供非 HTTP 内部调用与测试；密码插件认证入口不接受明文凭据）。 */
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
