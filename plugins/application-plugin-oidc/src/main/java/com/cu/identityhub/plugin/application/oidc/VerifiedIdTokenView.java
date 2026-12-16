package com.cu.identityhub.plugin.application.oidc;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * 已验签 id_token 的声明视图：验签通过后才允许离开 OIDC 插件，调用方据此建立本地会话，
 * 不接触 Nimbus 类型与令牌原文的解析细节。
 *
 * @param subject 主体标识（id_token 的 {@code sub} 声明）
 * @param claims  全部声明（键为声明名，值为声明原值）
 * @author kewen
 * @since 2026-12-16
 */
public record VerifiedIdTokenView(String subject, Map<String, Object> claims) {

    /** 声明清单收为不可变副本，防调用方改写污染验签结论。 */
    public VerifiedIdTokenView {
        claims = claims == null ? Map.of() : Collections.unmodifiableMap(new HashMap<>(claims));
    }

    /**
     * 读取字符串型声明。
     *
     * @param name 声明名（如 {@code employee_no}、{@code name}、{@code email}）
     * @return 字符串值；声明缺失或非字符串时返回 null
     */
    public String stringClaim(String name) {
        Object value = claims.get(name);
        return value instanceof String text ? text : null;
    }
}
