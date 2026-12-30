package com.cu.identityhub.host.crypto.internal.symmetric.algorithm.aes;

import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.SymmetricAlgorithmProvider;

/**
 * AES-128-GCM 对称认证加密实现：使用 JDK 原生 AES/GCM/NoPadding，16 字节密钥、
 * 每次加密独立生成 12 字节随机 IV 与 128 位认证标签，载荷布局为
 * {@code IV || ciphertext || tag}，信封头作为 AAD 参与认证。
 *
 * <p>与 {@link AesGcmAlgorithm} 共用包内 {@link AesGcmCipher} 运算逻辑，仅算法标识与
 * 密钥长度不同；失败统一转换为固定安全文案的加密异常，不泄露密钥、明文或密文。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class Aes128GcmAlgorithm implements SymmetricAlgorithmProvider {

    /** 信封与密钥环使用的算法标识。 */
    public static final String ALGORITHM_ID = "AES_128_GCM";

    /** AES-128 密钥长度（字节）。 */
    private static final int KEY_LENGTH_BYTES = 16;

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
