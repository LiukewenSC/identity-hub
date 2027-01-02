package com.cu.identityhub.crypto.internal.symmetric.algorithm.chacha;

import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.crypto.internal.symmetric.SymmetricEnvelopeCodec;
import com.cu.identityhub.crypto.internal.symmetric.algorithm.SymmetricAlgorithmProvider;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;

/**
 * ChaCha20-Poly1305 对称认证加密实现：使用 JDK 原生 {@code ChaCha20-Poly1305} 变换，
 * 32 字节密钥、每次加密独立生成 12 字节随机 nonce 与 16 字节认证标签，
 * 载荷布局为 {@code nonce || ciphertext || tag}，信封头作为 AAD 参与认证。
 *
 * <p>加解密失败统一转换为固定安全文案的加密异常，异常中不包含密钥、明文、密文或底层算法细节。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class ChaCha20Poly1305Algorithm implements SymmetricAlgorithmProvider {

    /** 信封与密钥环使用的算法标识。 */
    public static final String ALGORITHM_ID = "CHACHA20_POLY1305";

    /** ChaCha20 密钥长度（字节）。 */
    private static final int KEY_LENGTH_BYTES = 32;

    /** JCA 算法变换名。 */
    private static final String TRANSFORMATION = "ChaCha20-Poly1305";

    /** JCA 密钥算法名。 */
    private static final String KEY_ALGORITHM = "ChaCha20";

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
        // nonce 每调用独立随机：同一 32 字节密钥下 nonce 重用会同时破坏机密性与认证性，故绝不固定/递增复用。
        byte[] nonce = new byte[SymmetricEnvelopeCodec.IV_LENGTH_BYTES];
        secureRandom.nextBytes(nonce);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(keyMaterial, KEY_ALGORITHM),
                    new IvParameterSpec(nonce));
            if (aad != null && aad.length > 0) {
                cipher.updateAAD(aad);
            }
            byte[] encrypted = cipher.doFinal(plaintext);
            // JDK 输出把 Poly1305 标签附在密文尾部，前置 nonce 后即与 AES-GCM 一致的自描述布局。
            byte[] payload = new byte[nonce.length + encrypted.length];
            System.arraycopy(nonce, 0, payload, 0, nonce.length);
            System.arraycopy(encrypted, 0, payload, nonce.length, encrypted.length);
            return payload;
        } catch (GeneralSecurityException e) {
            throw new CryptoException(CryptoErrors.ENCRYPT_FAILED, "encryption operation failed");
        }
    }

    @Override
    public byte[] decrypt(byte[] keyMaterial, byte[] payload, byte[] aad) {
        validateKey(keyMaterial);
        if (payload == null
                || payload.length < SymmetricEnvelopeCodec.IV_LENGTH_BYTES + SymmetricEnvelopeCodec.TAG_LENGTH_BYTES) {
            throw new CryptoException(CryptoErrors.ENVELOPE_INVALID, "payload is too short");
        }
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keyMaterial, KEY_ALGORITHM),
                    new IvParameterSpec(payload, 0, SymmetricEnvelopeCodec.IV_LENGTH_BYTES));
            if (aad != null && aad.length > 0) {
                cipher.updateAAD(aad);
            }
            return cipher.doFinal(payload, SymmetricEnvelopeCodec.IV_LENGTH_BYTES,
                    payload.length - SymmetricEnvelopeCodec.IV_LENGTH_BYTES);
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
