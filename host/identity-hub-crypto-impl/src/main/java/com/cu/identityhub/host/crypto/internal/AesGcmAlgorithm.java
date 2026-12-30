package com.cu.identityhub.host.crypto.internal;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;

/**
 * 默认对称算法实现：JDK 原生 AES-256-GCM，每次加密独立生成 12 字节随机 IV，
 * 使用 128 位认证标签，载荷布局为 {@code IV || ciphertext || tag}。
 *
 * <p>密钥长度固定为 32 字节；加解密失败统一转换为固定安全文案的加密异常，
 * 异常中不包含密钥、明文、密文或底层算法细节。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class AesGcmAlgorithm implements CryptoAlgorithmProvider {

    /** 信封与密钥环使用的默认算法标识。 */
    public static final String ALGORITHM_ID = "AES_256_GCM";

    /** AES-256 密钥长度（字节）。 */
    private static final int KEY_LENGTH_BYTES = 32;

    /** GCM 认证标签长度（位）。 */
    private static final int TAG_LENGTH_BITS = 128;

    /** JCA 算法变换名。 */
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    /** 安全随机数生成器。 */
    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    public String algorithmId() {
        return ALGORITHM_ID;
    }

    @Override
    public int keyLengthBytes() {
        return KEY_LENGTH_BYTES;
    }

    @Override
    public byte[] encrypt(byte[] keyMaterial, byte[] plaintext, byte[] aad) {
        validateKey(keyMaterial);
        byte[] iv = new byte[EnvelopeCodec.IV_LENGTH_BYTES];
        secureRandom.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(keyMaterial, "AES"),
                    new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            if (aad != null && aad.length > 0) {
                cipher.updateAAD(aad);
            }
            byte[] encrypted = cipher.doFinal(plaintext);
            byte[] payload = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, payload, 0, iv.length);
            System.arraycopy(encrypted, 0, payload, iv.length, encrypted.length);
            return payload;
        } catch (GeneralSecurityException e) {
            throw new CryptoException(CryptoErrors.ENCRYPT_FAILED, "encryption operation failed");
        }
    }

    @Override
    public byte[] decrypt(byte[] keyMaterial, byte[] payload, byte[] aad) {
        validateKey(keyMaterial);
        if (payload == null
                || payload.length < EnvelopeCodec.IV_LENGTH_BYTES + EnvelopeCodec.TAG_LENGTH_BYTES) {
            throw new CryptoException(CryptoErrors.ENVELOPE_INVALID, "payload is too short");
        }
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keyMaterial, "AES"),
                    new GCMParameterSpec(TAG_LENGTH_BITS, payload, 0, EnvelopeCodec.IV_LENGTH_BYTES));
            if (aad != null && aad.length > 0) {
                cipher.updateAAD(aad);
            }
            return cipher.doFinal(payload, EnvelopeCodec.IV_LENGTH_BYTES,
                    payload.length - EnvelopeCodec.IV_LENGTH_BYTES);
        } catch (GeneralSecurityException e) {
            throw new CryptoException(CryptoErrors.DECRYPT_FAILED, "ciphertext authentication failed");
        }
    }

    private void validateKey(byte[] keyMaterial) {
        if (keyMaterial == null || keyMaterial.length != KEY_LENGTH_BYTES) {
            throw new CryptoException(CryptoErrors.KEY_INVALID, "key material must be 32 bytes");
        }
    }
}
