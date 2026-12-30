package com.cu.identityhub.host.crypto.internal.asymmetric.algorithm;

import com.cu.identityhub.host.crypto.CryptoException;

/**
 * 非对称公钥块加解算法提供者扩展点：按算法标识注册到 {@link AsymmetricAlgorithmRegistry}，
 * 负责密钥材料解析与匹配校验，以及纯公钥块加解密原语，不感知逻辑密钥名、信封格式与密钥环。
 *
 * <p>实现必须对密钥、明文与密文保持静默，失败时抛出固定安全 detail 的
 * {@link CryptoException}；不把信封布局或混合加密逻辑写入 provider，以便后续混合加密
 * 复用 wrap/unwrap 原语。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public interface AsymmetricAlgorithmProvider {

    /**
     * 返回算法标识（写入非对称信封第二段）。
     *
     * @return 算法标识
     */
    String algorithmId();

    /**
     * 解析并校验密钥对：PKCS#8 DER 私钥与 X.509 SPKI DER 公钥必须格式合法、算法一致且相互匹配。
     *
     * @param privateKeyDer PKCS#8 DER 私钥字节
     * @param publicKeyDer  X.509 SubjectPublicKeyInfo DER 公钥字节
     * @return 已解析的算法密钥对
     * @throws CryptoException 密钥材料非法、强度不足、算法不匹配或公私钥不匹配时抛出
     */
    AsymmetricKeyPair parseKeyPair(byte[] privateKeyDer, byte[] publicKeyDer);

    /**
     * 使用公钥加密短明文块。
     *
     * @param keyPair     已解析密钥对
     * @param plaintext   明文字节
     * @param headerBytes 信封头 UTF-8 字节，作为算法完整性绑定上下文（如 OAEP label）
     * @return 密文载荷字节
     * @throws CryptoException 明文为空/超限或加密失败时抛出
     */
    byte[] encrypt(AsymmetricKeyPair keyPair, byte[] plaintext, byte[] headerBytes);

    /**
     * 使用私钥解密短密文块。
     *
     * @param keyPair     已解析密钥对
     * @param ciphertext  密文载荷字节
     * @param headerBytes 信封头 UTF-8 字节，作为算法完整性绑定上下文（如 OAEP label）
     * @return 明文字节
     * @throws CryptoException 密文格式非法、被篡改或解密失败时抛出
     */
    byte[] decrypt(AsymmetricKeyPair keyPair, byte[] ciphertext, byte[] headerBytes);
}
