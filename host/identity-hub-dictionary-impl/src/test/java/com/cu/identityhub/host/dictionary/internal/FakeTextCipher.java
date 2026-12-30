package com.cu.identityhub.host.dictionary.internal;

import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;
import com.cu.identityhub.host.dictionary.TextCipher;

/**
 * 测试用确定性文本加解密器：密文带 enc: 前缀，便于验证落库值与明文响应。
 *
 * @author kewen
 * @since 2026-12-30
 */
final class FakeTextCipher implements TextCipher {

    static final String PREFIX = "enc:";

    @Override
    public String encrypt(String plaintext) {
        return PREFIX + plaintext;
    }

    @Override
    public String decrypt(String ciphertext) {
        if (ciphertext == null || !ciphertext.startsWith(PREFIX)) {
            throw new DictionaryException(DictionaryErrors.CIPHER_FAILED, null, "fake decrypt failed");
        }
        return ciphertext.substring(PREFIX.length());
    }
}
