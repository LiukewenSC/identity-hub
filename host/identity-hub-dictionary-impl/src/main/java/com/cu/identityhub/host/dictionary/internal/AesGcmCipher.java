package com.cu.identityhub.host.dictionary.internal;

import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;
import com.cu.identityhub.host.dictionary.TextCipher;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 默认文本加解密实现：AES-256-GCM、随机 12 字节 IV、128 位认证标签，密文格式为
 * {@code v1:Base64(IV || ciphertext || tag)}。
 *
 * <p>密钥为 Base64 编码的 32 字节值；首次加解密时才解析校验，缺失、非法、密文损坏或
 * 认证失败均失败关闭且不回退明文。异常信息不包含密钥、明文或密文内容。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class AesGcmCipher implements TextCipher {

    /** 密文版本前缀。 */
    static final String VERSION_PREFIX = "v1:";

    /** 加密算法。 */
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    /** GCM IV 长度（字节）。 */
    private static final int IV_LENGTH = 12;

    /** GCM 认证标签长度（位）。 */
    private static final int TAG_LENGTH_BITS = 128;

    /** AES-256 密钥长度（字节）。 */
    private static final int KEY_LENGTH_BYTES = 32;

    /** Base64 密钥配置文本。 */
    private final String base64Key;

    /** 安全随机数生成器。 */
    private final SecureRandom secureRandom;

    /** 延迟解析的密钥缓存。 */
    private volatile SecretKeySpec secretKey;

    /**
     * 创建加密实现。
     *
     * @param base64Key Base64 编码的 32 字节密钥，可为空；为空时仅在实际加解密时报错
     */
    public AesGcmCipher(String base64Key) {
        this.base64Key = base64Key;
        this.secureRandom = new SecureRandom();
    }

    @Override
    public String encrypt(String plaintext) {
        if (plaintext == null || plaintext.isEmpty()) {
            throw cipherFailed("plaintext is empty");
        }
        SecretKeySpec key = resolveKey();
        byte[] iv = new byte[IV_LENGTH];
        secureRandom.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] payload = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, payload, 0, iv.length);
            System.arraycopy(encrypted, 0, payload, iv.length, encrypted.length);
            return VERSION_PREFIX + Base64.getEncoder().encodeToString(payload);
        } catch (GeneralSecurityException e) {
            throw cipherFailed("encrypt failed");
        }
    }

    @Override
    public String decrypt(String ciphertext) {
        if (ciphertext == null || ciphertext.isEmpty()) {
            throw cipherFailed("ciphertext is empty");
        }
        if (!ciphertext.startsWith(VERSION_PREFIX)) {
            throw cipherFailed("unsupported ciphertext version");
        }
        byte[] payload;
        try {
            payload = Base64.getDecoder().decode(ciphertext.substring(VERSION_PREFIX.length()));
        } catch (IllegalArgumentException e) {
            throw cipherFailed("ciphertext is not valid base64");
        }
        int tagLengthBytes = TAG_LENGTH_BITS / 8;
        if (payload.length <= IV_LENGTH + tagLengthBytes) {
            throw cipherFailed("ciphertext payload is too short");
        }
        SecretKeySpec key = resolveKey();
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, payload, 0, IV_LENGTH));
            byte[] plain = cipher.doFinal(payload, IV_LENGTH, payload.length - IV_LENGTH);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw cipherFailed("decrypt failed");
        }
    }

    private SecretKeySpec resolveKey() {
        SecretKeySpec resolved = secretKey;
        if (resolved != null) {
            return resolved;
        }
        synchronized (this) {
            resolved = secretKey;
            if (resolved != null) {
                return resolved;
            }
            if (base64Key == null || base64Key.isBlank()) {
                throw cipherFailed("cipher key is missing");
            }
            byte[] keyBytes;
            try {
                keyBytes = Base64.getDecoder().decode(base64Key.trim());
            } catch (IllegalArgumentException e) {
                throw cipherFailed("cipher key is not valid base64");
            }
            if (keyBytes.length != KEY_LENGTH_BYTES) {
                throw cipherFailed("cipher key must decode to 32 bytes");
            }
            resolved = new SecretKeySpec(keyBytes, "AES");
            secretKey = resolved;
            return resolved;
        }
    }

    private static DictionaryException cipherFailed(String detail) {
        return new DictionaryException(DictionaryErrors.CIPHER_FAILED, null, detail);
    }
}
