package com.cu.identityhub.host.crypto.internal.symmetric;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证密文信封编解码的格式、版本、令牌与载荷边界。
 *
 * @author kewen
 * @since 2026-12-30
 */
class SymmetricEnvelopeCodecTest {

    private static final byte[] PAYLOAD = new byte[29];

    @Test
    void encodesAndDecodesEnvelope() {
        String envelope = SymmetricEnvelopeCodec.encode("AES_256_GCM", "dictionary", "dict-v1", PAYLOAD);

        assertThat(envelope).startsWith("ihc1.AES_256_GCM.dictionary.dict-v1.");
        SymmetricEnvelopeCodec.ParsedEnvelope parsed = SymmetricEnvelopeCodec.decode(envelope);
        assertThat(parsed.algorithm()).isEqualTo("AES_256_GCM");
        assertThat(parsed.keyName()).isEqualTo("dictionary");
        assertThat(parsed.keyId()).isEqualTo("dict-v1");
        assertThat(parsed.payload()).isEqualTo(PAYLOAD);
        assertThat(new String(parsed.aad(), StandardCharsets.UTF_8))
                .isEqualTo("ihc1.AES_256_GCM.dictionary.dict-v1");
    }

    @Test
    void rejectsWrongVersionAndMalformedEnvelope() {
        assertInvalid("v2.AES_256_GCM.dictionary.dict-v1." + payloadText());
        assertInvalid("ihc1.AES_256_GCM.dictionary");
        assertInvalid("ihc1.AES_256_GCM.dictionary.dict-v1");
        assertInvalid("ihc1.AES_256_GCM.dictionary.dict:v1." + payloadText());
        assertInvalid("ihc1.AES_256_GCM.dictionary.dict-v1.payload!");
        assertInvalid("ihc1.AES_256_GCM.dictionary.dict-v1." + payloadText() + "=");
        assertInvalid("ihc1.AES_256_GCM.dictionary.dict-v1.");
        assertInvalid("");
        assertInvalid(null);
    }

    @Test
    void rejectsShortPayloadAndInvalidTokens() {
        String shortEnvelope = "ihc1.AES_256_GCM.dictionary.dict-v1."
                + Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[28]);
        assertInvalid(shortEnvelope);

        assertThatThrownBy(() -> SymmetricEnvelopeCodec.encode("bad algorithm", "dictionary", "dict-v1", PAYLOAD))
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(CryptoErrors.ENVELOPE_INVALID.code());
        assertThatThrownBy(() -> SymmetricEnvelopeCodec.encode("AES_256_GCM", "dictionary", "dict-v1", new byte[28]))
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(CryptoErrors.ENVELOPE_INVALID.code());
    }

    private void assertInvalid(String envelope) {
        assertThatThrownBy(() -> SymmetricEnvelopeCodec.decode(envelope))
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(CryptoErrors.ENVELOPE_INVALID.code());
    }

    private String payloadText() {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(PAYLOAD);
    }
}
