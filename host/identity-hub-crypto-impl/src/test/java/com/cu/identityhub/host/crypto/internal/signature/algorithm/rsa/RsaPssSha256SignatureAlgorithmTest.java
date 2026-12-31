package com.cu.identityhub.host.crypto.internal.signature.algorithm.rsa;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import com.cu.identityhub.host.crypto.internal.signature.algorithm.SignatureKeyMaterial;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.spec.ECGenParameterSpec;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 RSA-PSS-SHA256 签名算法的密钥解析、配对与强度校验、签名验签往返、随机性与篡改失败关闭。
 *
 * @author kewen
 * @since 2026-12-31
 */
class RsaPssSha256SignatureAlgorithmTest {

    private static final byte[] SIGNED_BYTES = "ihs1.RSA_PSS_SHA256.audit-sign.v1\u0000rsa-原文-签名"
            .getBytes(StandardCharsets.UTF_8);

    private final RsaPssSha256SignatureAlgorithm algorithm = new RsaPssSha256SignatureAlgorithm();

    @Test
    void parsesPublicOnlyAndSigningKeyPairs() throws Exception {
        KeyPair keyPair = rsaKeyPair(2048);
        SignatureKeyMaterial publicOnly =
                algorithm.parseKeyMaterial(null, keyPair.getPublic().getEncoded());
        SignatureKeyMaterial full = parse(keyPair);

        assertThat(publicOnly.hasPrivateKey()).isFalse();
        assertThat(full.hasPrivateKey()).isTrue();
        assertFailure(() -> algorithm.sign(publicOnly, SIGNED_BYTES),
                CryptoErrors.KEY_UNAVAILABLE.code());
    }

    @Test
    void signsVerifiesWithRandomizedPssOutputAndPublicOnlyVerification() throws Exception {
        KeyPair keyPair = rsaKeyPair(2048);
        SignatureKeyMaterial full = parse(keyPair);
        SignatureKeyMaterial publicOnly =
                algorithm.parseKeyMaterial(null, keyPair.getPublic().getEncoded());

        byte[] first = algorithm.sign(full, SIGNED_BYTES);
        byte[] second = algorithm.sign(full, SIGNED_BYTES);

        assertThat(first).hasSize(256);
        assertThat(first).isNotEqualTo(second);
        algorithm.verify(full, SIGNED_BYTES, first);
        algorithm.verify(publicOnly, SIGNED_BYTES, first);
        algorithm.verify(publicOnly, SIGNED_BYTES, second);
    }

    @Test
    void rejectsTamperedSignedBytesAndSignature() throws Exception {
        KeyPair keyPair = rsaKeyPair(2048);
        SignatureKeyMaterial material = parse(keyPair);
        byte[] signature = algorithm.sign(material, SIGNED_BYTES);

        byte[] tamperedData = Arrays.copyOf(SIGNED_BYTES, SIGNED_BYTES.length);
        tamperedData[tamperedData.length - 1] ^= 0x01;
        assertFailure(() -> algorithm.verify(material, tamperedData, signature),
                CryptoErrors.SIGNATURE_INVALID.code());

        byte[] tamperedHeader = Arrays.copyOf(SIGNED_BYTES, SIGNED_BYTES.length);
        tamperedHeader[0] ^= 0x01;
        assertFailure(() -> algorithm.verify(material, tamperedHeader, signature),
                CryptoErrors.SIGNATURE_INVALID.code());

        byte[] tamperedSignature = Arrays.copyOf(signature, signature.length);
        tamperedSignature[0] ^= 0x01;
        assertFailure(() -> algorithm.verify(material, SIGNED_BYTES, tamperedSignature),
                CryptoErrors.SIGNATURE_INVALID.code());
        assertFailure(() -> algorithm.verify(material, SIGNED_BYTES, new byte[16]),
                CryptoErrors.SIGNATURE_INVALID.code());
        assertFailure(() -> algorithm.verify(material, SIGNED_BYTES, null),
                CryptoErrors.SIGNATURE_INVALID.code());
        assertFailure(() -> algorithm.verify(material, new byte[0], signature),
                CryptoErrors.SIGNATURE_INVALID.code());
        assertFailure(() -> algorithm.verify(material, null, signature),
                CryptoErrors.SIGNATURE_INVALID.code());
        assertFailure(() -> algorithm.sign(material, new byte[0]), CryptoErrors.SIGN_FAILED.code());
        assertFailure(() -> algorithm.sign(material, null), CryptoErrors.SIGN_FAILED.code());
    }

    @Test
    void rejectsWrongKeyPairWeakKeysInvalidDerAndForeignMaterial() throws Exception {
        KeyPair first = rsaKeyPair(2048);
        KeyPair second = rsaKeyPair(2048);
        SignatureKeyMaterial firstMaterial = parse(first);
        SignatureKeyMaterial secondPublic =
                algorithm.parseKeyMaterial(null, second.getPublic().getEncoded());
        byte[] signature = algorithm.sign(firstMaterial, SIGNED_BYTES);
        assertFailure(() -> algorithm.verify(secondPublic, SIGNED_BYTES, signature),
                CryptoErrors.SIGNATURE_INVALID.code());

        assertFailure(() -> algorithm.parseKeyMaterial(
                first.getPrivate().getEncoded(), second.getPublic().getEncoded()),
                CryptoErrors.KEY_INVALID.code());

        KeyPair weak = rsaKeyPair(1024);
        assertFailure(() -> parse(weak), CryptoErrors.KEY_INVALID.code());
        assertFailure(() -> algorithm.parseKeyMaterial(null, weak.getPublic().getEncoded()),
                CryptoErrors.KEY_INVALID.code());

        KeyPairGenerator ecGenerator = KeyPairGenerator.getInstance("EC");
        ecGenerator.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair ecKeyPair = ecGenerator.generateKeyPair();
        assertFailure(() -> algorithm.parseKeyMaterial(
                ecKeyPair.getPrivate().getEncoded(), ecKeyPair.getPublic().getEncoded()),
                CryptoErrors.KEY_INVALID.code());

        assertFailure(() -> algorithm.parseKeyMaterial(
                "not-der".getBytes(StandardCharsets.UTF_8), first.getPublic().getEncoded()),
                CryptoErrors.KEY_INVALID.code());
        assertFailure(() -> algorithm.parseKeyMaterial(
                first.getPrivate().getEncoded(), "not-der".getBytes(StandardCharsets.UTF_8)),
                CryptoErrors.KEY_INVALID.code());
        assertFailure(() -> algorithm.parseKeyMaterial(new byte[0], first.getPublic().getEncoded()),
                CryptoErrors.KEY_INVALID.code());
        assertFailure(() -> algorithm.parseKeyMaterial(null, new byte[0]),
                CryptoErrors.KEY_INVALID.code());
        assertFailure(() -> algorithm.parseKeyMaterial(null, null),
                CryptoErrors.KEY_INVALID.code());

        SignatureKeyMaterial foreign = new ForeignSignatureKeyMaterial();
        assertFailure(() -> algorithm.sign(foreign, SIGNED_BYTES), CryptoErrors.KEY_INVALID.code());
        assertFailure(() -> algorithm.verify(foreign, SIGNED_BYTES, signature),
                CryptoErrors.KEY_INVALID.code());
    }

    private SignatureKeyMaterial parse(KeyPair keyPair) {
        return algorithm.parseKeyMaterial(keyPair.getPrivate().getEncoded(), keyPair.getPublic().getEncoded());
    }

    private KeyPair rsaKeyPair(int bits) throws NoSuchAlgorithmException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(bits);
        return generator.generateKeyPair();
    }

    private void assertFailure(Runnable action, String expectedCode) {
        assertThatThrownBy(action::run)
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(expectedCode);
    }

    /**
     * 测试用非 RSA 签名密钥材料，验证 provider 类型校验。
     *
     * @author kewen
     * @since 2026-12-31
     */
    private static final class ForeignSignatureKeyMaterial implements SignatureKeyMaterial {

        @Override
        public boolean hasPrivateKey() {
            return true;
        }
    }
}
