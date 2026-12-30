package com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.rsa;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.AsymmetricKeyPair;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 RSA-OAEP-SHA256 算法的密钥解析、配对与强度校验、加解密往返、随机性与篡改失败关闭。
 *
 * @author kewen
 * @since 2026-12-31
 */
class RsaOaepSha256AlgorithmTest {

    private static final byte[] HEADER = "iha1.RSA_OAEP_SHA256.audit-detail.v1"
            .getBytes(StandardCharsets.UTF_8);
    private static final byte[] PLAINTEXT = "rsa-secret-明文".getBytes(StandardCharsets.UTF_8);

    private final RsaOaepSha256Algorithm algorithm = new RsaOaepSha256Algorithm();

    @Test
    void parsesKeyPairAndRoundTripsWithRandomizedCiphertext() throws Exception {
        KeyPair keyPair = rsaKeyPair(2048);
        AsymmetricKeyPair material = parse(keyPair);

        byte[] first = algorithm.encrypt(material, PLAINTEXT, HEADER);
        byte[] second = algorithm.encrypt(material, PLAINTEXT, HEADER);

        assertThat(first).isNotEqualTo(second);
        assertThat(algorithm.decrypt(material, first, HEADER)).isEqualTo(PLAINTEXT);
        assertThat(algorithm.decrypt(material, second, HEADER)).isEqualTo(PLAINTEXT);
    }

    @Test
    void rejectsDifferentHeaderLabelAndTamperedCiphertext() throws Exception {
        KeyPair keyPair = rsaKeyPair(2048);
        AsymmetricKeyPair material = parse(keyPair);
        byte[] ciphertext = algorithm.encrypt(material, PLAINTEXT, HEADER);

        byte[] otherHeader = "iha1.RSA_OAEP_SHA256.audit-detail.v2".getBytes(StandardCharsets.UTF_8);
        assertFailure(() -> algorithm.decrypt(material, ciphertext, otherHeader), CryptoErrors.DECRYPT_FAILED.code());
        assertFailure(() -> algorithm.decrypt(material, ciphertext, null), CryptoErrors.DECRYPT_FAILED.code());

        byte[] tampered = Arrays.copyOf(ciphertext, ciphertext.length);
        tampered[0] ^= 0x01;
        assertFailure(() -> algorithm.decrypt(material, tampered, HEADER), CryptoErrors.DECRYPT_FAILED.code());
        assertFailure(() -> algorithm.decrypt(material, new byte[16], HEADER), CryptoErrors.DECRYPT_FAILED.code());
        assertFailure(() -> algorithm.decrypt(material, null, HEADER), CryptoErrors.DECRYPT_FAILED.code());
    }

    @Test
    void enforcesRsaOaepPlaintextLengthLimit() throws Exception {
        KeyPair keyPair = rsaKeyPair(2048);
        AsymmetricKeyPair material = parse(keyPair);
        byte[] maxPlaintext = new byte[190];
        Arrays.fill(maxPlaintext, (byte) 0x5A);

        byte[] encrypted = algorithm.encrypt(material, maxPlaintext, HEADER);
        assertThat(algorithm.decrypt(material, encrypted, HEADER)).isEqualTo(maxPlaintext);

        byte[] tooLong = new byte[191];
        assertFailure(() -> algorithm.encrypt(material, tooLong, HEADER), CryptoErrors.ENCRYPT_FAILED.code());
        assertFailure(() -> algorithm.encrypt(material, new byte[0], HEADER), CryptoErrors.ENCRYPT_FAILED.code());
        assertFailure(() -> algorithm.encrypt(material, null, HEADER), CryptoErrors.ENCRYPT_FAILED.code());
    }

    @Test
    void rejectsMismatchedPrivatePublicKeyAndWeakKeys() throws Exception {
        KeyPair first = rsaKeyPair(2048);
        KeyPair second = rsaKeyPair(2048);
        assertFailure(() -> algorithm.parseKeyPair(first.getPrivate().getEncoded(), second.getPublic().getEncoded()),
                CryptoErrors.KEY_INVALID.code());

        KeyPair weak = rsaKeyPair(1024);
        assertFailure(() -> algorithm.parseKeyPair(weak.getPrivate().getEncoded(), weak.getPublic().getEncoded()),
                CryptoErrors.KEY_INVALID.code());
        assertFailure(() -> algorithm.parseKeyPair("not-der".getBytes(StandardCharsets.UTF_8),
                first.getPublic().getEncoded()), CryptoErrors.KEY_INVALID.code());
        assertFailure(() -> algorithm.parseKeyPair(first.getPrivate().getEncoded(),
                "not-der".getBytes(StandardCharsets.UTF_8)), CryptoErrors.KEY_INVALID.code());
        assertFailure(() -> algorithm.parseKeyPair(new byte[0], first.getPublic().getEncoded()),
                CryptoErrors.KEY_INVALID.code());
        assertFailure(() -> algorithm.parseKeyPair(first.getPrivate().getEncoded(), null),
                CryptoErrors.KEY_INVALID.code());
    }

    @Test
    void rejectsDecryptWithWrongKeyPairOrWrongKeyType() throws Exception {
        KeyPair first = rsaKeyPair(2048);
        KeyPair second = rsaKeyPair(2048);
        AsymmetricKeyPair firstMaterial = parse(first);
        AsymmetricKeyPair secondMaterial = parse(second);
        byte[] ciphertext = algorithm.encrypt(firstMaterial, PLAINTEXT, HEADER);

        assertFailure(() -> algorithm.decrypt(secondMaterial, ciphertext, HEADER), CryptoErrors.DECRYPT_FAILED.code());
        assertFailure(() -> algorithm.encrypt(new ForeignKeyPair(), PLAINTEXT, HEADER), CryptoErrors.KEY_INVALID.code());
        assertFailure(() -> algorithm.decrypt(new ForeignKeyPair(), ciphertext, HEADER), CryptoErrors.KEY_INVALID.code());
    }

    private AsymmetricKeyPair parse(KeyPair keyPair) {
        return algorithm.parseKeyPair(keyPair.getPrivate().getEncoded(), keyPair.getPublic().getEncoded());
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
     * 测试用非 RSA 密钥对载体，验证 provider 类型校验。
     *
     * @author kewen
     * @since 2026-12-31
     */
    private static final class ForeignKeyPair implements AsymmetricKeyPair {
    }
}
