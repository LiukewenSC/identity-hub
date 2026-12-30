package com.cu.identityhub.host.dictionary;

/**
 * 文本加解密扩展点：只处理字符串，不绑定具体业务模型。
 *
 * <p>默认实现委托宿主统一加密服务（逻辑密钥 {@code dictionary}，AES-256-GCM 与 {@code ihc1} 信封）；
 * 宿主可声明自定义 Bean 完全替换默认实现，字典服务只依赖本接口。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public interface TextCipher {

    /**
     * 加密明文。
     *
     * @param plaintext 明文
     * @return 密文字符串
     */
    String encrypt(String plaintext);

    /**
     * 解密密文。
     *
     * @param ciphertext 密文字符串
     * @return 明文
     */
    String decrypt(String ciphertext);
}
