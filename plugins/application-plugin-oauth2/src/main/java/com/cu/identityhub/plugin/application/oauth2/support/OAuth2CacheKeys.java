package com.cu.identityhub.plugin.application.oauth2.support;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

/**
 * OAuth2 协议状态进入缓存 key 前的哈希工具：避免授权码、token 明文出现在
 * Redis key、监控和慢日志中。
 *
 * @author kewen
 * @since 2026-12-08
 */
final class OAuth2CacheKeys {

    /** 工具类不允许实例化。 */
    private OAuth2CacheKeys() {
    }

    /**
     * 计算 SHA-256 的 Base64URL 摘要。
     *
     * @param value 原始值
     * @return 无填充的 Base64URL 摘要
     */
    static String sha256(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("OAuth2 credential must not be blank");
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
