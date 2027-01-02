package com.cu.identityhub.crypto.internal.symmetric.algorithm.aes;

import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.crypto.internal.symmetric.SymmetricEnvelopeCodec;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;

/**
 * 包内共享的 JDK 原生 AES-GCM 运算实现：按构造时声明的密钥长度执行加解密，
 * 每次加密独立生成 12 字节随机 IV、使用 128 位认证标签，
 * 载荷布局为 {@code IV || ciphertext || tag}。
 *
 * <p>供 {@link AesGcmAlgorithm} 与 {@link Aes128GcmAlgorithm} 复用；
 * 加解密失败统一转换为固定安全文案的加密异常，异常中不包含密钥、明文、密文或底层算法细节。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
final class AesGcmCipher {

    /** GCM 认证标签长度（位）。 */
    private static final int TAG_LENGTH_BITS = 128;

    /** JCA 算法变换名。 */
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    /** JCA 密钥算法名。 */
    private static final String KEY_ALGORITHM = "AES";

    /** 该实现要求的密钥长度（字节）。 */
    private final int keyLengthBytes;

    /** 安全随机数生成器。 */
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * 创建指定密钥长度的 AES-GCM 运算实现。
     *
     * @param keyLengthBytes 密钥长度（字节）
     */
    AesGcmCipher(int keyLengthBytes) {
        this.keyLengthBytes = keyLengthBytes;
    }

    /**
     * 加密明文并返回 {@code IV || ciphertext || tag} 载荷。
     *
     * @param keyMaterial 密钥材料
     * @param plaintext   明文字节
     * @param aad         附加认证数据
     * @return 载荷字节
     */
    byte[] encrypt(byte[] keyMaterial, byte[] plaintext, byte[] aad) {
        validateKey(keyMaterial);
        // IV 每条加密全新随机：同密钥下 GCM 的 IV 重用可恢复认证子密钥并伪造密文，故不可计数复用或固定。
        byte[] iv = new byte[SymmetricEnvelopeCodec.IV_LENGTH_BYTES];
        secureRandom.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(keyMaterial, KEY_ALGORITHM),
                    new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            if (aad != null && aad.length > 0) {
                cipher.updateAAD(aad);
            }
            byte[] encrypted = cipher.doFinal(plaintext);
            // JCA 的 doFinal 输出尾部自带认证标签，前置 IV 后形成统一的 IV||密文||tag 载荷。
            byte[] payload = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, payload, 0, iv.length);
            System.arraycopy(encrypted, 0, payload, iv.length, encrypted.length);
            return payload;
        } catch (GeneralSecurityException e) {
            throw new CryptoException(CryptoErrors.ENCRYPT_FAILED, "encryption operation failed");
        }
    }

    /**
     * 解密载荷并校验认证标签。
     *
     * @param keyMaterial 密钥材料
     * @param payload     {@code IV || ciphertext || tag} 载荷
     * @param aad         附加认证数据
     * @return 明文字节
     */
    byte[] decrypt(byte[] keyMaterial, byte[] payload, byte[] aad) {
        validateKey(keyMaterial);
        if (payload == null
                || payload.length < SymmetricEnvelopeCodec.IV_LENGTH_BYTES + SymmetricEnvelopeCodec.TAG_LENGTH_BYTES) {
            throw new CryptoException(CryptoErrors.ENVELOPE_INVALID, "payload is too short");
        }
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keyMaterial, KEY_ALGORITHM),
                    new GCMParameterSpec(TAG_LENGTH_BITS, payload, 0, SymmetricEnvelopeCodec.IV_LENGTH_BYTES));
            if (aad != null && aad.length > 0) {
                cipher.updateAAD(aad);
            }
            // 解密从 IV 之后开始喂密文+标签，标签在 doFinal 内验证；头字节在参数构造时已被当作 IV 消费掉。
            return cipher.doFinal(payload, SymmetricEnvelopeCodec.IV_LENGTH_BYTES,
                    payload.length - SymmetricEnvelopeCodec.IV_LENGTH_BYTES);
        } catch (GeneralSecurityException e) {
            throw new CryptoException(CryptoErrors.DECRYPT_FAILED, "ciphertext authentication failed");
        }
    }

    private void validateKey(byte[] keyMaterial) {
        if (keyMaterial == null || keyMaterial.length != keyLengthBytes) {
            throw new CryptoException(CryptoErrors.KEY_INVALID,
                    "key material must be " + keyLengthBytes + " bytes");
        }
    }
}
