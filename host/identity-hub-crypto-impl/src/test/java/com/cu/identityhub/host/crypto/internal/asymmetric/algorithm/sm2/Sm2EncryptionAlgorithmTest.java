package com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.sm2;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.AsymmetricKeyPair;
import org.bouncycastle.asn1.gm.GMNamedCurves;
import org.bouncycastle.asn1.x9.X9ECParameters;
import org.bouncycastle.crypto.AsymmetricCipherKeyPair;
import org.bouncycastle.crypto.generators.ECKeyPairGenerator;
import org.bouncycastle.crypto.params.ECDomainParameters;
import org.bouncycastle.crypto.params.ECKeyGenerationParameters;
import org.bouncycastle.crypto.params.ECNamedDomainParameters;
import org.bouncycastle.crypto.util.PrivateKeyInfoFactory;
import org.bouncycastle.crypto.util.SubjectPublicKeyInfoFactory;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.spec.ECGenParameterSpec;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 SM2 算法的密钥解析、密钥对校验、C1C3C2 密文布局、加解密往返与篡改失败关闭。
 *
 * @author kewen
 * @since 2026-12-31
 */
class Sm2EncryptionAlgorithmTest {

    private static final X9ECParameters SM2_PARAMETERS = GMNamedCurves.getByName("sm2p256v1");
    private static final ECDomainParameters SM2_DOMAIN = new ECDomainParameters(SM2_PARAMETERS);
    private static final byte[] HEADER = "iha1.SM2.audit-detail.v1".getBytes(StandardCharsets.UTF_8);
    private static final byte[] PLAINTEXT = "sm2-secret-明文".getBytes(StandardCharsets.UTF_8);
    private static final int C1_LENGTH_BYTES = 65;
    private static final int C3_LENGTH_BYTES = 32;

    private final Sm2EncryptionAlgorithm algorithm = new Sm2EncryptionAlgorithm();

    @Test
    void parsesKeyPairAndRoundTripsWithC1C3C2Layout() throws Exception {
        KeyMaterial keyMaterial = generateSm2KeyMaterial();
        AsymmetricKeyPair material = algorithm.parseKeyPair(keyMaterial.privateDer(), keyMaterial.publicDer());

        byte[] first = algorithm.encrypt(material, PLAINTEXT, HEADER);
        byte[] second = algorithm.encrypt(material, PLAINTEXT, HEADER);

        assertThat(first).hasSize(C1_LENGTH_BYTES + C3_LENGTH_BYTES + PLAINTEXT.length);
        assertThat(first[0]).isEqualTo((byte) 0x04);
        assertThat(first).isNotEqualTo(second);
        assertThat(algorithm.decrypt(material, first, HEADER)).isEqualTo(PLAINTEXT);
        assertThat(algorithm.decrypt(material, second, HEADER)).isEqualTo(PLAINTEXT);
    }

    @Test
    void parsesNamedCurveEncodedKeyPair() throws Exception {
        ECNamedDomainParameters namedDomain = new ECNamedDomainParameters(
                GMNamedCurves.getOID("sm2p256v1"), SM2_DOMAIN);
        ECKeyPairGenerator generator = new ECKeyPairGenerator();
        generator.init(new ECKeyGenerationParameters(namedDomain, new SecureRandom()));
        AsymmetricCipherKeyPair keyPair = generator.generateKeyPair();
        byte[] privateDer = PrivateKeyInfoFactory.createPrivateKeyInfo(keyPair.getPrivate()).getEncoded();
        byte[] publicDer = SubjectPublicKeyInfoFactory.createSubjectPublicKeyInfo(keyPair.getPublic()).getEncoded();

        AsymmetricKeyPair material = algorithm.parseKeyPair(privateDer, publicDer);
        byte[] ciphertext = algorithm.encrypt(material, PLAINTEXT, HEADER);

        assertThat(algorithm.decrypt(material, ciphertext, HEADER)).isEqualTo(PLAINTEXT);
    }

    @Test
    void rejectsTamperedC1C3C2Segments() throws Exception {
        KeyMaterial keyMaterial = generateSm2KeyMaterial();
        AsymmetricKeyPair material = algorithm.parseKeyPair(keyMaterial.privateDer(), keyMaterial.publicDer());
        byte[] ciphertext = algorithm.encrypt(material, PLAINTEXT, HEADER);

        byte[] tamperedC1 = Arrays.copyOf(ciphertext, ciphertext.length);
        tamperedC1[1] ^= 0x01;
        assertFailure(() -> algorithm.decrypt(material, tamperedC1, HEADER), CryptoErrors.DECRYPT_FAILED.code());

        byte[] tamperedC3 = Arrays.copyOf(ciphertext, ciphertext.length);
        tamperedC3[C1_LENGTH_BYTES] ^= 0x01;
        assertFailure(() -> algorithm.decrypt(material, tamperedC3, HEADER), CryptoErrors.DECRYPT_FAILED.code());

        byte[] tamperedC2 = Arrays.copyOf(ciphertext, ciphertext.length);
        tamperedC2[tamperedC2.length - 1] ^= 0x01;
        assertFailure(() -> algorithm.decrypt(material, tamperedC2, HEADER), CryptoErrors.DECRYPT_FAILED.code());

        assertFailure(() -> algorithm.decrypt(material, new byte[16], HEADER), CryptoErrors.DECRYPT_FAILED.code());
        assertFailure(() -> algorithm.decrypt(material, null, HEADER), CryptoErrors.DECRYPT_FAILED.code());
    }

    @Test
    void rejectsWrongKeyPairMismatchAndNonSm2CurveKeys() throws Exception {
        KeyMaterial first = generateSm2KeyMaterial();
        KeyMaterial second = generateSm2KeyMaterial();
        AsymmetricKeyPair firstMaterial = algorithm.parseKeyPair(first.privateDer(), first.publicDer());
        AsymmetricKeyPair secondMaterial = algorithm.parseKeyPair(second.privateDer(), second.publicDer());
        byte[] ciphertext = algorithm.encrypt(firstMaterial, PLAINTEXT, HEADER);

        assertFailure(() -> algorithm.decrypt(secondMaterial, ciphertext, HEADER), CryptoErrors.DECRYPT_FAILED.code());
        assertFailure(() -> algorithm.parseKeyPair(first.privateDer(), second.publicDer()),
                CryptoErrors.KEY_INVALID.code());

        KeyPairGenerator ecGenerator = KeyPairGenerator.getInstance("EC");
        ecGenerator.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair p256 = ecGenerator.generateKeyPair();
        assertFailure(() -> algorithm.parseKeyPair(p256.getPrivate().getEncoded(), p256.getPublic().getEncoded()),
                CryptoErrors.KEY_INVALID.code());

        assertFailure(() -> algorithm.parseKeyPair("not-der".getBytes(StandardCharsets.UTF_8), first.publicDer()),
                CryptoErrors.KEY_INVALID.code());
        assertFailure(() -> algorithm.parseKeyPair(first.privateDer(), new byte[0]),
                CryptoErrors.KEY_INVALID.code());
        assertFailure(() -> algorithm.parseKeyPair(null, first.publicDer()), CryptoErrors.KEY_INVALID.code());
    }

    @Test
    void rejectsWrongKeyTypeAndEmptyPlaintext() throws Exception {
        KeyMaterial keyMaterial = generateSm2KeyMaterial();
        assertFailure(() -> algorithm.encrypt(new ForeignKeyPair(), PLAINTEXT, HEADER), CryptoErrors.KEY_INVALID.code());
        assertFailure(() -> algorithm.decrypt(new ForeignKeyPair(), new byte[32], HEADER),
                CryptoErrors.KEY_INVALID.code());

        AsymmetricKeyPair material = algorithm.parseKeyPair(keyMaterial.privateDer(), keyMaterial.publicDer());
        assertFailure(() -> algorithm.encrypt(material, new byte[0], HEADER), CryptoErrors.ENCRYPT_FAILED.code());
        assertFailure(() -> algorithm.encrypt(material, null, HEADER), CryptoErrors.ENCRYPT_FAILED.code());
    }

    private KeyMaterial generateSm2KeyMaterial() throws Exception {
        ECKeyPairGenerator generator = new ECKeyPairGenerator();
        generator.init(new ECKeyGenerationParameters(SM2_DOMAIN, new SecureRandom()));
        AsymmetricCipherKeyPair keyPair = generator.generateKeyPair();
        byte[] privateDer = PrivateKeyInfoFactory.createPrivateKeyInfo(keyPair.getPrivate()).getEncoded();
        byte[] publicDer = SubjectPublicKeyInfoFactory.createSubjectPublicKeyInfo(keyPair.getPublic()).getEncoded();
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
     * 测试用非 SM2 密钥对载体，验证 provider 类型校验。
     *
     * @author kewen
     * @since 2026-12-31
     */
    private static final class ForeignKeyPair implements AsymmetricKeyPair {
    }
}
