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
 * <p>密钥长度固定为 32 字节；加解密运算委托包内共享 {@link AesGcmCipher}，
 * 失败统一转换为固定安全文案的加密异常，异常中不包含密钥、明文、密文或底层算法细节。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class AesGcmAlgorithm implements CryptoAlgorithmProvider {

    /** 信封与密钥环使用的默认算法标识。 */
    public static final String ALGORITHM_ID = "AES_256_GCM";

    /** AES-256 密钥长度（字节）。 */
    private static final int KEY_LENGTH_BYTES = 32;

    /** 包内共享的 AES-GCM 运算实现。 */
    private final AesGcmCipher cipher = new AesGcmCipher(KEY_LENGTH_BYTES);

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
        return cipher.encrypt(keyMaterial, plaintext, aad);
    }

    @Override
    public byte[] decrypt(byte[] keyMaterial, byte[] payload, byte[] aad) {
        return cipher.decrypt(keyMaterial, payload, aad);
    }
}
