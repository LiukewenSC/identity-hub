package com.cu.identityhub.plugin.authentication.emailcode;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * 验证码哈希工具：缓存只保存随机盐与 SHA-256(salt || code)，
 * 比较时使用常量时间方法，避免按字节短路。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class EmailCodeHasher {

    private final SecureRandom secureRandom = new SecureRandom();

    /** 生成 16 字节随机盐的 URL-safe Base64 表示。 */
    public String newSalt() {
        byte[] salt = new byte[16];
        secureRandom.nextBytes(salt);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(salt);
    }

    /**
     * 计算 SHA-256(salt || ":" || code) 的小写十六进制摘要。
     *
     * @throws IllegalStateException 运行环境不提供 SHA-256 时抛出
     */
    public String hash(String salt, String code) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(salt.getBytes(StandardCharsets.UTF_8));
            digest.update((byte) ':');
            digest.update(code.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /** 常量时间比较用户输入与已保存哈希。 */
    public boolean matches(String salt, String code, String expectedHash) {
        if (salt == null || code == null || expectedHash == null) {
            return false;
        }
        byte[] actual = hash(salt, code).getBytes(StandardCharsets.US_ASCII);
        byte[] expected = expectedHash.getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(actual, expected);
    }
}
