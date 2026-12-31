package com.cu.identityhub.host.crypto.internal.hybrid;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证混合密文信封编解码的格式、版本、令牌、长度前缀与载荷切分边界。
 *
 * @author kewen
 * @since 2026-12-31
 */
class HybridEnvelopeCodecTest {

    private static final byte[] WRAPPED_DEK = new byte[] {1, 2, 3, 4};
    private static final byte[] SYMMETRIC_PAYLOAD = new byte[] {5, 6, 7, 8, 9};

    @Test
    void encodesAndDecodesEnvelopeWithLengthPrefix() {
        String envelope = HybridEnvelopeCodec.encode(
                "RSA_OAEP_SHA256", "AES_256_GCM", "audit-detail", "v1", WRAPPED_DEK, SYMMETRIC_PAYLOAD);

        assertThat(envelope).startsWith("ihh1.RSA_OAEP_SHA256.AES_256_GCM.audit-detail.v1.");
        String[] parts = envelope.split("\\.", -1);
        assertThat(parts).hasSize(6);
        byte[] rawPayload = Base64.getUrlDecoder().decode(parts[5]);
        assertThat(rawPayload[0]).isEqualTo((byte) 0);
        assertThat(rawPayload[1]).isEqualTo((byte) 4);
        assertThat(rawPayload).hasSize(2 + WRAPPED_DEK.length + SYMMETRIC_PAYLOAD.length);

        HybridEnvelopeCodec.ParsedEnvelope parsed = HybridEnvelopeCodec.decode(envelope);
        assertThat(parsed.wrapAlgorithm()).isEqualTo("RSA_OAEP_SHA256");
        assertThat(parsed.contentAlgorithm()).isEqualTo("AES_256_GCM");
        assertThat(parsed.keyName()).isEqualTo("audit-detail");
        assertThat(parsed.keyId()).isEqualTo("v1");
        assertThat(parsed.wrappedDek()).isEqualTo(WRAPPED_DEK);
        assertThat(parsed.symmetricPayload()).isEqualTo(SYMMETRIC_PAYLOAD);
        assertThat(new String(parsed.headerBytes(), StandardCharsets.UTF_8))
                .isEqualTo("ihh1.RSA_OAEP_SHA256.AES_256_GCM.audit-detail.v1");
    }

    @Test
    void decodesTwoByteBigEndianLengthPrefix() {
        byte[] wrapped = new byte[258];
        for (int i = 0; i < wrapped.length; i++) {
            wrapped[i] = (byte) (i & 0xFF);
        }
        String envelope = HybridEnvelopeCodec.encode(
                "SM2", "SM4_GCM", "sm2-key", "sm2-v1", wrapped, SYMMETRIC_PAYLOAD);

        HybridEnvelopeCodec.ParsedEnvelope parsed = HybridEnvelopeCodec.decode(envelope);
        assertThat(parsed.wrappedDek()).isEqualTo(wrapped);
        assertThat(parsed.symmetricPayload()).isEqualTo(SYMMETRIC_PAYLOAD);
    }

    @Test
    void rejectsWrongVersionAndMalformedEnvelope() {
        assertInvalid("v2.RSA_OAEP_SHA256.AES_256_GCM.audit-detail.v1." + payloadText());
        assertInvalid("iha1.RSA_OAEP_SHA256.audit-detail.v1." + payloadText());
        assertInvalid("ihc1.AES_256_GCM.audit-detail.v1." + payloadText());
        assertInvalid("ihh1.RSA_OAEP_SHA256.AES_256_GCM.audit-detail");
        assertInvalid("ihh1.RSA_OAEP_SHA256.AES_256_GCM.audit-detail.v1");
        assertInvalid("ihh1.RSA_OAEP_SHA256.AES_256_GCM.audit-detail.v1.extra." + payloadText());
        assertInvalid("ihh1.RSA_OAEP_SHA256.AES_256_GCM.audit-detail.bad:key." + payloadText());
        assertInvalid("ihh1.RSA_OAEP_SHA256.AES_256_GCM.audit-detail.v1.payload!");
        assertInvalid("ihh1.RSA_OAEP_SHA256.AES_256_GCM.audit-detail.v1." + payloadText() + "=");
        assertInvalid("");
        assertInvalid(null);
    }

    @Test
    void rejectsEmptyOrInvalidPayloadOnEncode() {
        assertEnvelopeInvalid(() -> HybridEnvelopeCodec.encode(
                "bad wrap", "AES_256_GCM", "audit-detail", "v1", WRAPPED_DEK, SYMMETRIC_PAYLOAD));
        assertEnvelopeInvalid(() -> HybridEnvelopeCodec.encode(
                "RSA_OAEP_SHA256", "bad content", "audit-detail", "v1", WRAPPED_DEK, SYMMETRIC_PAYLOAD));
        assertEnvelopeInvalid(() -> HybridEnvelopeCodec.encode(
                "RSA_OAEP_SHA256", "AES_256_GCM", "bad key", "v1", WRAPPED_DEK, SYMMETRIC_PAYLOAD));
        assertEnvelopeInvalid(() -> HybridEnvelopeCodec.encode(
                "RSA_OAEP_SHA256", "AES_256_GCM", "audit-detail", "v1", null, SYMMETRIC_PAYLOAD));
        assertEnvelopeInvalid(() -> HybridEnvelopeCodec.encode(
                "RSA_OAEP_SHA256", "AES_256_GCM", "audit-detail", "v1", new byte[0], SYMMETRIC_PAYLOAD));
        assertEnvelopeInvalid(() -> HybridEnvelopeCodec.encode(
                "RSA_OAEP_SHA256", "AES_256_GCM", "audit-detail", "v1",
                new byte[HybridEnvelopeCodec.MAX_WRAPPED_DEK_LENGTH_BYTES + 1], SYMMETRIC_PAYLOAD));
        assertEnvelopeInvalid(() -> HybridEnvelopeCodec.encode(
                "RSA_OAEP_SHA256", "AES_256_GCM", "audit-detail", "v1", WRAPPED_DEK, null));
        assertEnvelopeInvalid(() -> HybridEnvelopeCodec.encode(
                "RSA_OAEP_SHA256", "AES_256_GCM", "audit-detail", "v1", WRAPPED_DEK, new byte[0]));
    }

    @Test
    void rejectsInvalidLengthPrefixAndTruncatedPayload() {
        assertInvalid("ihh1.RSA_OAEP_SHA256.AES_256_GCM.audit-detail.v1."
                + Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[] {0, 0, 7}));
        assertInvalid("ihh1.RSA_OAEP_SHA256.AES_256_GCM.audit-detail.v1."
                + Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[] {0, 5, 7, 8, 9}));
        assertInvalid("ihh1.RSA_OAEP_SHA256.AES_256_GCM.audit-detail.v1."
                + Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[] {0, 1, 9}));
        assertInvalid("ihh1.RSA_OAEP_SHA256.AES_256_GCM.audit-detail.v1."
                + Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[] {0, 1}));
    }

    private void assertInvalid(String envelope) {
        assertEnvelopeInvalid(() -> HybridEnvelopeCodec.decode(envelope));
    }

    private void assertEnvelopeInvalid(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(CryptoErrors.ENVELOPE_INVALID.code());
    }

    private String payloadText() {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(new byte[] {0, 4, 1, 2, 3, 4, 9});
    }
}
