package com.cu.identityhub.host.crypto.internal.symmetric.algorithm.chacha;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import com.cu.identityhub.host.crypto.internal.symmetric.SymmetricEnvelopeCodec;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 ChaCha20-Poly1305 算法：随机 nonce、AAD 绑定、篡改检测、32 字节密钥与载荷校验。
 *
 * @author kewen
 * @since 2026-12-30
 */
class ChaCha20Poly1305AlgorithmTest {

    private final ChaCha20Poly1305Algorithm algorithm = new ChaCha20Poly1305Algorithm();
    private final byte[] key = new byte[32];

    ChaCha20Poly1305AlgorithmTest() {
        for (int i = 0; i < key.length; i++) {
            key[i] = (byte) (i + 1);
        }
    }

    @Test
    void exposesAlgorithmMetadata() {
        assertThat(algorithm.algorithmId()).isEqualTo("CHACHA20_POLY1305");
        assertThat(algorithm.keyLengthBytes()).isEqualTo(32);
    }

    @Test
    void encryptsAndDecryptsWithFreshRandomNonce() {
        byte[] aad = "ihc1.CHACHA20_POLY1305.dictionary.dict-v1".getBytes(StandardCharsets.UTF_8);
        byte[] plaintext = "secret value".getBytes(StandardCharsets.UTF_8);

        byte[] first = algorithm.encrypt(key, plaintext, aad);
        byte[] second = algorithm.encrypt(key, plaintext, aad);

        assertThat(first.length).isGreaterThanOrEqualTo(SymmetricEnvelopeCodec.MIN_PAYLOAD_LENGTH_BYTES);
        assertThat(first).isNotEqualTo(second);
        assertThat(Arrays.copyOf(first, SymmetricEnvelopeCodec.IV_LENGTH_BYTES))
                .isNotEqualTo(Arrays.copyOf(second, SymmetricEnvelopeCodec.IV_LENGTH_BYTES));
        assertThat(algorithm.decrypt(key, first, aad)).isEqualTo(plaintext);
        assertThat(algorithm.decrypt(key, second, aad)).isEqualTo(plaintext);
    }

    @Test
    void failsOnTamperedPayloadOrAad() {
        byte[] aad = "ihc1.CHACHA20_POLY1305.dictionary.dict-v1".getBytes(StandardCharsets.UTF_8);
        byte[] encrypted = algorithm.encrypt(key, "secret".getBytes(StandardCharsets.UTF_8), aad);

        byte[] tampered = encrypted.clone();
        tampered[tampered.length - 1] ^= 0x01;
        assertFailure(() -> algorithm.decrypt(key, tampered, aad), CryptoErrors.DECRYPT_FAILED.code());

        assertFailure(() -> algorithm.decrypt(key, encrypted,
                "ihc1.CHACHA20_POLY1305.sp-code.spcode-v1".getBytes(StandardCharsets.UTF_8)),
                CryptoErrors.DECRYPT_FAILED.code());
    }

    @Test
    void rejectsInvalidKeyAndShortPayload() {
        assertFailure(() -> algorithm.encrypt(new byte[16], new byte[1], new byte[0]),
                CryptoErrors.KEY_INVALID.code());
        assertFailure(() -> algorithm.decrypt(new byte[16], new byte[29], new byte[0]),
                CryptoErrors.KEY_INVALID.code());
        assertFailure(() -> algorithm.decrypt(key, new byte[27], new byte[0]),
                CryptoErrors.ENVELOPE_INVALID.code());
    }

    private void assertFailure(Runnable action, String expectedCode) {
        assertThatThrownBy(action::run)
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(expectedCode);
    }
}
