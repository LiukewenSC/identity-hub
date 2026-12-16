package com.cu.identityhub.core.cache;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

/**
 * 敏感 key 摘要工具：bearer secret 使用 SHA-256，PII 使用 HMAC-SHA256。
 * <p>纯 JDK 算法且为内核与插件共用的共享内核能力，故位于 core 而非缓存实现模块：
 * 插件只能依赖 core，不能反向依赖宿主缓存实现模块。</p>
 *
 * @author kewen
 * @since 2026-12-08
 */
public final class CacheKeyHasher {

    /** Base64 URL 编码器，不带填充。 */
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

    /** PII HMAC 密钥。 */
    private final String hmacSecret;

    /**
     * 构造摘要工具。
     *
     * @param hmacSecret PII HMAC 密钥；为空时禁止调用 HMAC 方法
     */
    public CacheKeyHasher(String hmacSecret) {
        this.hmacSecret = hmacSecret == null ? "" : hmacSecret;
    }

    /**
     * 计算 SHA-256 摘要，用于授权码、token、state、session id 等随机 bearer 值。
     *
     * @param value 原始值
     * @return Base64 URL 编码的摘要
     * @throws IllegalArgumentException value 为 null 时抛出
     * @throws IllegalStateException SHA-256 不可用时抛出
     */
    public String sha256(String value) {
        if (value == null) {
            throw new IllegalArgumentException("Value to hash must not be null");
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return ENCODER.encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /**
     * 计算 HMAC-SHA256 摘要，用于邮箱、手机号等 PII，防止离线枚举。
     *
     * @param value 原值
     * @return Base64 URL 编码的摘要
     * @throws IllegalArgumentException value 为 null 时抛出
     * @throws IllegalStateException 未配置 HMAC 密钥时抛出
     */
    public String hmacSha256(String value) {
        if (value == null) {
            throw new IllegalArgumentException("Value to hash must not be null");
        }
        if (hmacSecret.isBlank()) {
            throw new IllegalStateException("identity-hub.cache.key-hmac-secret is required for PII keys");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return ENCODER.encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }
}
