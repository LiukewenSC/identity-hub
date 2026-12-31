package com.cu.identityhub.host.crypto.internal.signature;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证非对称签名信封编解码的格式、版本、令牌、载荷边界与签名输入帧构造。
 *
 * @author kewen
 * @since 2026-12-31
 */
class SignatureEnvelopeCodecTest {

    private static final byte[] SIGNATURE = new byte[] {1, 2, 3, 4};

    @Test
    void encodesAndDecodesEnvelope() {
        String envelope = SignatureEnvelopeCodec.encode("SM2_SM3", "audit-sign", "v1", SIGNATURE);

        assertThat(envelope).startsWith("ihs1.SM2_SM3.audit-sign.v1.");
        SignatureEnvelopeCodec.ParsedEnvelope parsed = SignatureEnvelopeCodec.decode(envelope);
        assertThat(parsed.algorithm()).isEqualTo("SM2_SM3");
        assertThat(parsed.keyName()).isEqualTo("audit-sign");
        assertThat(parsed.keyId()).isEqualTo("v1");
        assertThat(parsed.signature()).isEqualTo(SIGNATURE);
        assertThat(new String(parsed.headerBytes(), StandardCharsets.UTF_8))
                .isEqualTo("ihs1.SM2_SM3.audit-sign.v1");
    }

    @Test
    void buildsFramedSigningInputWithNullSeparator() {
        String plaintext = "签名原文-utf8";
        byte[] headerBytes = "ihs1.RSA_PSS_SHA256.audit-sign.v1".getBytes(StandardCharsets.UTF_8);
        byte[] plaintextBytes = plaintext.getBytes(StandardCharsets.UTF_8);

        byte[] input = SignatureEnvelopeCodec.signingInput(
                "RSA_PSS_SHA256", "audit-sign", "v1", plaintext);

        assertThat(input).hasSize(headerBytes.length + 1 + plaintextBytes.length);
        assertThat(input[headerBytes.length]).isEqualTo((byte) 0);
        byte[] expected = new byte[input.length];
        System.arraycopy(headerBytes, 0, expected, 0, headerBytes.length);
        expected[headerBytes.length] = 0;
        System.arraycopy(plaintextBytes, 0, expected, headerBytes.length + 1, plaintextBytes.length);
        assertThat(input).isEqualTo(expected);

        SignatureEnvelopeCodec.ParsedEnvelope parsed = new SignatureEnvelopeCodec.ParsedEnvelope(
                "RSA_PSS_SHA256", "audit-sign", "v1", SIGNATURE);
        assertThat(parsed.signingInput(plaintext)).isEqualTo(expected);
    }

    @Test
    void rejectsWrongVersionAndMalformedEnvelope() {
        assertInvalid("iha1.SM2_SM3.audit-sign.v1." + signatureText());
        assertInvalid("ihc1.SM2_SM3.audit-sign.v1." + signatureText());
        assertInvalid("ihh1.RSA_PSS_SHA256.AES_256_GCM.audit-sign.v1." + signatureText());
        assertInvalid("ihs1.SM2_SM3.audit-sign.v1");
        assertInvalid("ihs1.SM2_SM3.audit-sign.v1." + signatureText() + ".extra");
        assertInvalid("ihs1.SM2_SM3.audit-sign.v:v1." + signatureText());
        assertInvalid("ihs1.SM2_SM3.audit-sign.v1.payload!");
        assertInvalid("ihs1.SM2_SM3.audit-sign.v1." + signatureText() + "=");
        assertInvalid("ihs1.SM2_SM3.audit-sign.v1.");
        assertInvalid("");
        assertInvalid(null);
    }

    @Test
    void rejectsEmptySignatureAndInvalidTokensOnEncode() {
        assertEnvelopeInvalid(() -> SignatureEnvelopeCodec.encode(
                "SM2_SM3", "audit-sign", "v1", new byte[0]));
        assertEnvelopeInvalid(() -> SignatureEnvelopeCodec.encode(
                "SM2_SM3", "audit-sign", "v1", null));
        assertEnvelopeInvalid(() -> SignatureEnvelopeCodec.encode(
                "bad algorithm", "audit-sign", "v1", SIGNATURE));
        assertEnvelopeInvalid(() -> SignatureEnvelopeCodec.encode(
                "SM2_SM3", "bad:key", "v1", SIGNATURE));
        assertEnvelopeInvalid(() -> SignatureEnvelopeCodec.encode(
                "SM2_SM3", "audit-sign", "bad version", SIGNATURE));
        assertEnvelopeInvalid(() -> SignatureEnvelopeCodec.signingInput(
                "SM2_SM3", "audit-sign", "v1", null));
        assertEnvelopeInvalid(() -> SignatureEnvelopeCodec.signingInput(null, new byte[0]));
        assertEnvelopeInvalid(() -> SignatureEnvelopeCodec.signingInput(new byte[0], null));
    }

    private void assertInvalid(String envelope) {
        assertEnvelopeInvalid(() -> SignatureEnvelopeCodec.decode(envelope));
    }

    private void assertEnvelopeInvalid(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(CryptoErrors.ENVELOPE_INVALID.code());
    }

    private String signatureText() {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(SIGNATURE);
    }
}
