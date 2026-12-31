package com.cu.identityhub.host.crypto;

/**
 * 宿主统一混合文本加解密契约：调用方按逻辑密钥名加密与解密字符串，密文为独立自描述混合信封。
 *
 * <p>实现复用非对称密钥对封装一次性数据密钥（DEK），并使用可配置的对称认证加密算法加密正文，
 * 产出独立于 {@code iha1} 与 {@code ihc1} 的 {@code ihh1} 信封；调用方不感知 DEK、算法与载荷布局。
 * 非对称密钥材料复用既有非对称密钥配置与轮转语义，不新增密钥类型。业务语义错误由调用方将
 * {@link CryptoException} 映射为各自稳定的业务错误。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public interface HybridEncryptionService {

    /**
     * 使用指定逻辑密钥 active 版本公钥封装一次性 DEK，并以配置的内容算法加密 UTF-8 文本。
     *
     * @param keyName   对应非对称逻辑密钥名的逻辑密钥标识
     * @param plaintext 非空明文
     * @return 自描述混合密文信封
     * @throws CryptoException 密钥缺失/非法、算法不支持、配置非法或加密失败时抛出
     */
    String encryptText(String keyName, String plaintext);

    /**
     * 使用指定逻辑密钥解封 DEK 并解密混合密文信封。
     *
     * @param keyName    调用方期望的逻辑密钥名
     * @param ciphertext 混合密文信封
     * @return 原明文
     * @throws CryptoException 信封非法、密钥缺失/非法、算法不支持或解密失败时抛出
     */
    String decryptText(String keyName, String ciphertext);
}
