package com.cu.identityhub.host.crypto.internal.symmetric.algorithm;

/**
 * 对称认证加密算法提供者扩展点：按算法标识注册到 {@link SymmetricAlgorithmRegistry}，
 * 实现负责密钥长度约束与 IV/密文/标签布局，不感知逻辑密钥名与密钥环。
 *
 * <p>实现必须对密钥、明文与密文保持静默，失败时抛出固定安全 detail 的
 * {@link com.cu.identityhub.host.crypto.CryptoException}。</p>
 *
 * <p>非对称算法（签名、非对称加解密、KEM 等）不使用本接口，后续应新增独立契约，
 * 实现放在 {@code internal.asymmetric.algorithm.<算法>} 子包。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public interface SymmetricAlgorithmProvider {

    /**
     * 返回算法标识（写入信封第二段）。
     *
     * @return 算法标识
     */
    String algorithmId();

    /**
     * 返回密钥材料要求的字节长度。
     *
     * @return 密钥字节长度
     */
    int keyLengthBytes();

    /**
     * 加密明文并返回 {@code IV || 密文 || 认证标签}。
     *
     * @param keyMaterial 密钥材料
     * @param plaintext   明文字节
     * @param aad         附加认证数据
     * @return 载荷字节
     */
    byte[] encrypt(byte[] keyMaterial, byte[] plaintext, byte[] aad);

    /**
     * 解密载荷并校验认证标签。
     *
     * @param keyMaterial 密钥材料
     * @param payload     {@code IV || 密文 || 认证标签}
     * @param aad         附加认证数据
     * @return 明文字节
     */
    byte[] decrypt(byte[] keyMaterial, byte[] payload, byte[] aad);
}
