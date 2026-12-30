package com.cu.identityhub.host.crypto;

/**
 * 宿主统一非对称文本加解密契约：调用方按逻辑密钥名以公钥加密、私钥解密字符串，密文为独立自描述信封。
 *
 * <p>实现负责非对称信封编解码、算法分发与密钥对解析；调用方不感知算法、密钥版本与载荷布局。
 * 本契约只提供纯公钥块加解密，不包含混合加密、签名/验签或 KEM；业务语义错误由调用方将
 * {@link CryptoException} 映射为各自稳定的业务错误。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public interface AsymmetricEncryptionService {

    /**
     * 使用指定逻辑密钥 active 版本的公钥加密 UTF-8 文本。
     *
     * @param keyName   逻辑密钥名
     * @param plaintext 非空明文
     * @return 自描述非对称密文信封
     * @throws CryptoException 密钥缺失/非法、算法不支持、明文超限或加密失败时抛出
     */
    String encryptText(String keyName, String plaintext);

    /**
     * 使用指定逻辑密钥的私钥解密非对称密文信封。
     *
     * @param keyName    调用方期望的逻辑密钥名
     * @param ciphertext 非对称密文信封
     * @return 原明文
     * @throws CryptoException 信封非法、密钥缺失/非法、算法不支持或解密失败时抛出
     */
    String decryptText(String keyName, String ciphertext);
}
