package com.cu.identityhub.host.dictionary.internal;

import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证默认 AES-256-GCM 加解密实现的往返、随机 IV、版本格式、失败关闭与篡改检测。
 *
 * @author kewen
 * @since 2026-12-30
 */
class AesGcmCipherTest {

    private static final String KEY = Base64.getEncoder().encodeToString(fillKey());

    @Test
    void encryptsAndDecryptsWithRandomIvAndVersionPrefix() {
        AesGcmCipher cipher = new AesGcmCipher(KEY);
        String first = cipher.encrypt("机密值");
        String second = cipher.encrypt("机密值");

        assertThat(first).startsWith(AesGcmCipher.VERSION_PREFIX);
        assertThat(first).isNotEqualTo(second);
        assertThat(first).doesNotContain("机密值");
        assertThat(cipher.decrypt(first)).isEqualTo("机密值");
        assertThat(cipher.decrypt(second)).isEqualTo("机密值");
    }

    @Test
    void rejectsMissingOrInvalidKeyAndEmptyPlaintext() {
        assertCipherFailed(() -> new AesGcmCipher(null).encrypt("value"));
        assertCipherFailed(() -> new AesGcmCipher("   ").decrypt("v1:AAAA"));
        assertCipherFailed(() -> new AesGcmCipher("not-base64!!").encrypt("value"));
        assertCipherFailed(() -> new AesGcmCipher(Base64.getEncoder().encodeToString(new byte[16]))
                .encrypt("value"));
        assertCipherFailed(() -> new AesGcmCipher(KEY).encrypt(""));
        assertCipherFailed(() -> new AesGcmCipher(KEY).decrypt(null));
    }

    @Test
    void rejectsUnknownVersionMalformedOrTamperedCiphertext() {
        AesGcmCipher cipher = new AesGcmCipher(KEY);
        String ciphertext = cipher.encrypt("value");

        assertCipherFailed(() -> cipher.decrypt("v2:AAAA"));
        assertCipherFailed(() -> cipher.decrypt("v1:not-base64!!"));
        assertCipherFailed(() -> cipher.decrypt("v1:AAAA"));

        byte[] payload = Base64.getDecoder().decode(ciphertext.substring(AesGcmCipher.VERSION_PREFIX.length()));
        payload[payload.length - 1] ^= 0x01;
        String tampered = AesGcmCipher.VERSION_PREFIX + Base64.getEncoder().encodeToString(payload);
        assertCipherFailed(() -> cipher.decrypt(tampered));
    }

    private static void assertCipherFailed(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(DictionaryException.class)
                .satisfies(error -> {
                    DictionaryException exception = (DictionaryException) error;
                    assertThat(exception.getCode()).isEqualTo(DictionaryErrors.CIPHER_FAILED.code());
                    assertThat(exception.getMessage()).doesNotContain("value");
                });
    }

    private static byte[] fillKey() {
        byte[] bytes = new byte[32];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) (i + 1);
        }
        return bytes;
    }
}
