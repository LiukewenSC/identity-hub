package com.cu.identityhub.host.crypto.internal.asymmetric;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证非对称密文信封编解码的格式、版本、令牌与载荷边界。
 *
 * @author kewen
 * @since 2026-12-31
 */
class AsymmetricEnvelopeCodecTest {

    private static final byte[] PAYLOAD = new byte[] {1, 2, 3, 4};

    @Test
    void encodesAndDecodesEnvelope() {
        String envelope = AsymmetricEnvelopeCodec.encode("RSA_OAEP_SHA256", "audit-detail", "v1", PAYLOAD);

        assertThat(envelope).startsWith("iha1.RSA_OAEP_SHA256.audit-detail.v1.");
        AsymmetricEnvelopeCodec.ParsedEnvelope parsed = AsymmetricEnvelopeCodec.decode(envelope);
        assertThat(parsed.algorithm()).isEqualTo("RSA_OAEP_SHA256");
        assertThat(parsed.keyName()).isEqualTo("audit-detail");
        assertThat(parsed.keyId()).isEqualTo("v1");
        assertThat(parsed.payload()).isEqualTo(PAYLOAD);
        assertThat(new String(parsed.aad(), StandardCharsets.UTF_8))
                .isEqualTo("iha1.RSA_OAEP_SHA256.audit-detail.v1");
    }

    @Test
    void rejectsWrongVersionAndMalformedEnvelope() {
        assertInvalid("v2.RSA_OAEP_SHA256.audit-detail.v1." + payloadText());
        assertInvalid("ihc1.RSA_OAEP_SHA256.audit-detail.v1." + payloadText());
        assertInvalid("iha1.RSA_OAEP_SHA256.audit-detail");
        assertInvalid("iha1.RSA_OAEP_SHA256.audit-detail.v1");
        assertInvalid("iha1.RSA_OAEP_SHA256.audit-detail.v:v1." + payloadText());
        assertInvalid("iha1.RSA_OAEP_SHA256.audit-detail.v1.payload!");
        assertInvalid("iha1.RSA_OAEP_SHA256.audit-detail.v1." + payloadText() + "=");
        assertInvalid("iha1.RSA_OAEP_SHA256.audit-detail.v1.");
        assertInvalid("");
        assertInvalid(null);
    }

    @Test
    void rejectsEmptyPayloadAndInvalidTokens() {
        assertInvalid("iha1.RSA_OAEP_SHA256.audit-detail.v1.");

        assertEnvelopeInvalid(() -> AsymmetricEnvelopeCodec.encode(
                "bad algorithm", "audit-detail", "v1", PAYLOAD));
        assertEnvelopeInvalid(() -> AsymmetricEnvelopeCodec.encode(
                "RSA_OAEP_SHA256", "audit-detail", "v1", new byte[0]));
        assertEnvelopeInvalid(() -> AsymmetricEnvelopeCodec.encode(
                "RSA_OAEP_SHA256", "audit-detail", "v1", null));
    }

    private void assertInvalid(String envelope) {
        assertEnvelopeInvalid(() -> AsymmetricEnvelopeCodec.decode(envelope));
    }

    private void assertEnvelopeInvalid(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(CryptoErrors.ENVELOPE_INVALID.code());
    }

    private String payloadText() {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(PAYLOAD);
    }
}
