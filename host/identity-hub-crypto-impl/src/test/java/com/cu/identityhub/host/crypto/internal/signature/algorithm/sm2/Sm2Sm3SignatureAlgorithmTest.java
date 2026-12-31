package com.cu.identityhub.host.crypto.internal.signature.algorithm.sm2;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import com.cu.identityhub.host.crypto.internal.signature.algorithm.SignatureKeyMaterial;
import org.bouncycastle.asn1.gm.GMNamedCurves;
import org.bouncycastle.asn1.x9.X9ECParameters;
import org.bouncycastle.crypto.AsymmetricCipherKeyPair;
import org.bouncycastle.crypto.generators.ECKeyPairGenerator;
import org.bouncycastle.crypto.params.ECDomainParameters;
import org.bouncycastle.crypto.params.ECKeyGenerationParameters;
import org.bouncycastle.crypto.signers.StandardDSAEncoding;
import org.bouncycastle.crypto.util.PrivateKeyInfoFactory;
import org.bouncycastle.crypto.util.SubjectPublicKeyInfoFactory;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.spec.ECGenParameterSpec;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 SM2-SM3 签名算法的密钥解析、配对与曲线校验、签名验签往返、DER 编码与篡改失败关闭。
 *
 * @author kewen
 * @since 2026-12-31
 */
class Sm2Sm3SignatureAlgorithmTest {

    private static final X9ECParameters SM2_PARAMETERS = GMNamedCurves.getByName("sm2p256v1");
    private static final ECDomainParameters SM2_DOMAIN = new ECDomainParameters(SM2_PARAMETERS);
    private static final byte[] SIGNED_BYTES = "ihs1.SM2_SM3.audit-sign.v1\u0000sm2-原文-签名"
            .getBytes(StandardCharsets.UTF_8);

    private final Sm2Sm3SignatureAlgorithm algorithm = new Sm2Sm3SignatureAlgorithm();

    @Test
    void parsesPublicOnlyAndSigningKeyPairs() throws Exception {
        KeyMaterial keyMaterial = generateSm2KeyMaterial();
        SignatureKeyMaterial publicOnly =
                algorithm.parseKeyMaterial(null, keyMaterial.publicDer());
        SignatureKeyMaterial full = parse(keyMaterial);

        assertThat(publicOnly.hasPrivateKey()).isFalse();
        assertThat(full.hasPrivateKey()).isTrue();
        assertFailure(() -> algorithm.sign(publicOnly, SIGNED_BYTES),
                CryptoErrors.KEY_UNAVAILABLE.code());
    }

    @Test
    void signsVerifiesWithDerEncodingAndRandomization() throws Exception {
        KeyMaterial keyMaterial = generateSm2KeyMaterial();
        SignatureKeyMaterial full = parse(keyMaterial);
        SignatureKeyMaterial publicOnly =
                algorithm.parseKeyMaterial(null, keyMaterial.publicDer());

        byte[] first = algorithm.sign(full, SIGNED_BYTES);
        byte[] second = algorithm.sign(full, SIGNED_BYTES);

        assertThat(first).isNotEqualTo(second);
        assertThat(first[0]).isEqualTo((byte) 0x30);
        BigInteger[] components = StandardDSAEncoding.INSTANCE.decode(SM2_DOMAIN.getN(), first);
        assertThat(components).hasSize(2);
        assertThat(components[0]).isPositive().isLessThan(SM2_DOMAIN.getN());
        assertThat(components[1]).isPositive().isLessThan(SM2_DOMAIN.getN());
        algorithm.verify(full, SIGNED_BYTES, first);
        algorithm.verify(publicOnly, SIGNED_BYTES, first);
        algorithm.verify(publicOnly, SIGNED_BYTES, second);
    }

    @Test
    void rejectsTamperedSignedBytesSignatureAndMalformedDer() throws Exception {
        KeyMaterial keyMaterial = generateSm2KeyMaterial();
        SignatureKeyMaterial material = parse(keyMaterial);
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
        tamperedSignature[tamperedSignature.length - 1] ^= 0x01;
        assertFailure(() -> algorithm.verify(material, SIGNED_BYTES, tamperedSignature),
                CryptoErrors.SIGNATURE_INVALID.code());
        assertFailure(() -> algorithm.verify(material, SIGNED_BYTES,
                Arrays.copyOf(signature, signature.length - 1)), CryptoErrors.SIGNATURE_INVALID.code());
        assertFailure(() -> algorithm.verify(material, SIGNED_BYTES, new byte[] {0x30, 0x00}),
                CryptoErrors.SIGNATURE_INVALID.code());
        assertFailure(() -> algorithm.verify(material, SIGNED_BYTES, null),
                CryptoErrors.SIGNATURE_INVALID.code());
        assertFailure(() -> algorithm.verify(material, SIGNED_BYTES, new byte[0]),
                CryptoErrors.SIGNATURE_INVALID.code());
        assertFailure(() -> algorithm.verify(material, new byte[0], signature),
                CryptoErrors.SIGNATURE_INVALID.code());
        assertFailure(() -> algorithm.verify(material, null, signature),
                CryptoErrors.SIGNATURE_INVALID.code());
        assertFailure(() -> algorithm.sign(material, new byte[0]), CryptoErrors.SIGN_FAILED.code());
        assertFailure(() -> algorithm.sign(material, null), CryptoErrors.SIGN_FAILED.code());
    }

    @Test
    void rejectsWrongKeyPairMismatchNonSm2AndInvalidDer() throws Exception {
        KeyMaterial first = generateSm2KeyMaterial();
        KeyMaterial second = generateSm2KeyMaterial();
        SignatureKeyMaterial firstMaterial = parse(first);
        SignatureKeyMaterial secondPublic = algorithm.parseKeyMaterial(null, second.publicDer());
        byte[] signature = algorithm.sign(firstMaterial, SIGNED_BYTES);
        assertFailure(() -> algorithm.verify(secondPublic, SIGNED_BYTES, signature),
                CryptoErrors.SIGNATURE_INVALID.code());

        assertFailure(() -> algorithm.parseKeyMaterial(first.privateDer(), second.publicDer()),
                CryptoErrors.KEY_INVALID.code());

        KeyPairGenerator ecGenerator = KeyPairGenerator.getInstance("EC");
        ecGenerator.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair p256 = ecGenerator.generateKeyPair();
        assertFailure(() -> algorithm.parseKeyMaterial(
                p256.getPrivate().getEncoded(), p256.getPublic().getEncoded()),
                CryptoErrors.KEY_INVALID.code());

        KeyPairGenerator rsaGenerator = KeyPairGenerator.getInstance("RSA");
        rsaGenerator.initialize(2048);
        KeyPair rsa = rsaGenerator.generateKeyPair();
        assertFailure(() -> algorithm.parseKeyMaterial(null, rsa.getPublic().getEncoded()),
                CryptoErrors.KEY_INVALID.code());
        assertFailure(() -> algorithm.parseKeyMaterial(
                rsa.getPrivate().getEncoded(), first.publicDer()),
                CryptoErrors.KEY_INVALID.code());

        assertFailure(() -> algorithm.parseKeyMaterial(
                "not-der".getBytes(StandardCharsets.UTF_8), first.publicDer()),
                CryptoErrors.KEY_INVALID.code());
        assertFailure(() -> algorithm.parseKeyMaterial(
                first.privateDer(), "not-der".getBytes(StandardCharsets.UTF_8)),
                CryptoErrors.KEY_INVALID.code());
        assertFailure(() -> algorithm.parseKeyMaterial(new byte[0], first.publicDer()),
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

    private SignatureKeyMaterial parse(KeyMaterial keyMaterial) {
        return algorithm.parseKeyMaterial(keyMaterial.privateDer(), keyMaterial.publicDer());
    }

    private KeyMaterial generateSm2KeyMaterial() throws Exception {
        ECKeyPairGenerator generator = new ECKeyPairGenerator();
        generator.init(new ECKeyGenerationParameters(SM2_DOMAIN, new SecureRandom()));
        AsymmetricCipherKeyPair keyPair = generator.generateKeyPair();
        byte[] privateDer = PrivateKeyInfoFactory.createPrivateKeyInfo(keyPair.getPrivate()).getEncoded();
        byte[] publicDer = SubjectPublicKeyInfoFactory
                .createSubjectPublicKeyInfo(keyPair.getPublic()).getEncoded();
        return new KeyMaterial(privateDer, publicDer);
    }

    private void assertFailure(Runnable action, String expectedCode) {
        assertThatThrownBy(action::run)
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(expectedCode);
    }

    /**
     * 测试用 SM2 密钥编码材料。
     *
     * @param privateDer PKCS#8 DER 私钥
     * @param publicDer  X.509 SPKI DER 公钥
     * @author kewen
     * @since 2026-12-31
     */
    private record KeyMaterial(byte[] privateDer, byte[] publicDer) {
    }

    /**
     * 测试用非 SM2 签名密钥材料，验证 provider 类型校验。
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
