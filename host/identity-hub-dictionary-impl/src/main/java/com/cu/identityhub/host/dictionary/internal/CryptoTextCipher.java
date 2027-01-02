package com.cu.identityhub.host.dictionary.internal;

import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.crypto.SymmetricEncryptionService;
import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;
import com.cu.identityhub.host.dictionary.TextCipher;

/**
 * 默认数据字典文本加解密实现：委托宿主统一加密服务，固定使用逻辑密钥 {@code dictionary}。
 *
 * <p>加密异常统一转换为数据字典稳定的 {@code DICTIONARY_CIPHER_FAILED} 错误，
 * 固定安全文案不回显密钥、明文或密文；字典服务只依赖 {@link TextCipher} 契约，
 * 宿主声明自定义 Bean 时本适配器不会生效。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class CryptoTextCipher implements TextCipher {

    /** 数据字典落库加密使用的逻辑密钥名。 */
    public static final String KEY_NAME = "dictionary";

    /** 宿主统一加密服务。 */
    private final SymmetricEncryptionService encryptionService;

    /**
     * 创建字典文本加解密适配器。
     *
     * @param encryptionService 宿主统一加密服务
     */
    public CryptoTextCipher(SymmetricEncryptionService encryptionService) {
        this.encryptionService = encryptionService;
    }

    @Override
    public String encrypt(String plaintext) {
        try {
            return encryptionService.encryptText(KEY_NAME, plaintext);
        } catch (CryptoException e) {
            // 只映射字典域稳定错误码、不透传加密域异常：底层错误细节（含 keyId/算法）不应进入字典接口契约。
            throw new DictionaryException(DictionaryErrors.CIPHER_FAILED, null, "dictionary encryption failed");
        }
    }

    @Override
    public String decrypt(String ciphertext) {
        try {
            return encryptionService.decryptText(KEY_NAME, ciphertext);
        } catch (CryptoException e) {
            // 解密失败同样只归一字典错误码：篡改与密钥缺失对字典调用方是同一件事，都按失败关闭处理、不回退明文。
            throw new DictionaryException(DictionaryErrors.CIPHER_FAILED, null, "dictionary decryption failed");
        }
    }
}
