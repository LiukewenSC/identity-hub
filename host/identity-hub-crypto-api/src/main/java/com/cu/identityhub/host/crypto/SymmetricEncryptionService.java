package com.cu.identityhub.host.crypto;

/**
 * 宿主统一对称文本加解密契约：调用方按逻辑密钥名加密与解密字符串，密文为自描述信封。
 *
 * <p>实现负责对称信封编解码、算法分发与密钥环解析；调用方不感知算法、密钥版本与 IV 布局。
 * 非对称能力不复用本契约。业务语义错误由调用方将 {@link CryptoException} 映射为各自稳定的业务错误。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public interface SymmetricEncryptionService {

    /**
     * 使用指定逻辑密钥加密 UTF-8 文本。
     *
     * @param keyName   逻辑密钥名，如 {@code dictionary}、{@code sp-code}
     * @param plaintext 非空明文
     * @return 自描述密文信封
     * @throws CryptoException 密钥缺失/非法、算法不支持或加密失败时抛出
     */
    String encryptText(String keyName, String plaintext);

    /**
     * 使用指定逻辑密钥解密自描述密文信封。
     *
     * @param keyName    调用方期望的逻辑密钥名
     * @param ciphertext 密文信封
     * @return 原明文
     * @throws CryptoException 信封非法、密钥缺失/非法、算法不支持或认证失败时抛出
     */
    String decryptText(String keyName, String ciphertext);
}
