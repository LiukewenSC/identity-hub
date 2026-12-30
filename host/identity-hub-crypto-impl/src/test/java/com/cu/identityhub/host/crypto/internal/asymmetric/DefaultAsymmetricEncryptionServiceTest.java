package com.cu.identityhub.host.crypto.internal.asymmetric;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmRegistry;
import com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.rsa.RsaOaepSha256Algorithm;
import com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.sm2.Sm2EncryptionAlgorithm;
import org.bouncycastle.asn1.gm.GMNamedCurves;
import org.bouncycastle.asn1.x9.X9ECParameters;
import org.bouncycastle.crypto.AsymmetricCipherKeyPair;
import org.bouncycastle.crypto.generators.ECKeyPairGenerator;
import org.bouncycastle.crypto.params.ECDomainParameters;
import org.bouncycastle.crypto.params.ECKeyGenerationParameters;
import org.bouncycastle.crypto.util.PrivateKeyInfoFactory;
import org.bouncycastle.crypto.util.SubjectPublicKeyInfoFactory;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证非对称文本加解密服务：iha1 信封字段、信封头与载荷绑定、版本轮转、密钥隔离、错误脱敏与能力边界。
 *
 * @author kewen
 * @since 2026-12-31
 */
class DefaultAsymmetricEncryptionServiceTest {

    private static final String RSA_ALGORITHM = "RSA_OAEP_SHA256";
    private static final String SM2_ALGORITHM = "SM2";
    private static final String PLAINTEXT = "asymmetric-secret-明文";

    private static final KeyMaterial RSA_V1 = rsaKeyMaterial(2048);
    private static final KeyMaterial RSA_V2 = rsaKeyMaterial(2048);
    private static final KeyMaterial SM2_V1 = sm2KeyMaterial();
    private static final KeyMaterial SM2_V2 = sm2KeyMaterial();

    @Test
    void encryptsWithIha1EnvelopeAndDecryptsForBothAlgorithms() {
        DefaultAsymmetricEncryptionService service = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v1", true, Map.of("v1", material(RSA_V1))),
                "sm2-key", definition(SM2_ALGORITHM, "v1", true, Map.of("v1", material(SM2_V1)))));

        assertRoundTrip(service, "rsa-key", "iha1.RSA_OAEP_SHA256.rsa-key.v1.");
        assertRoundTrip(service, "sm2-key", "iha1.SM2.sm2-key.v1.");
    }

    @Test
    void keepsHistoricalVersionsDecryptableAndFailsAfterRemoval() {
        DefaultAsymmetricEncryptionService v1Only = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v1", true, Map.of("v1", material(RSA_V1))),
                "sm2-key", definition(SM2_ALGORITHM, "v1", true, Map.of("v1", material(SM2_V1)))));
        String oldRsa = v1Only.encryptText("rsa-key", PLAINTEXT);
        String oldSm2 = v1Only.encryptText("sm2-key", PLAINTEXT);

        Map<String, AsymmetricKeyProperties.KeyMaterial> rsaMaterials = new LinkedHashMap<>();
        rsaMaterials.put("v1", material(RSA_V1));
        rsaMaterials.put("v2", material(RSA_V2));
        Map<String, AsymmetricKeyProperties.KeyMaterial> sm2Materials = new LinkedHashMap<>();
        sm2Materials.put("v1", material(SM2_V1));
        sm2Materials.put("v2", material(SM2_V2));
        DefaultAsymmetricEncryptionService rotated = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v2", true, rsaMaterials),
                "sm2-key", definition(SM2_ALGORITHM, "v2", true, sm2Materials)));

        assertThat(rotated.decryptText("rsa-key", oldRsa)).isEqualTo(PLAINTEXT);
        assertThat(rotated.decryptText("sm2-key", oldSm2)).isEqualTo(PLAINTEXT);
        assertThat(rotated.encryptText("rsa-key", PLAINTEXT))
                .startsWith("iha1.RSA_OAEP_SHA256.rsa-key.v2.");
        assertThat(rotated.encryptText("sm2-key", PLAINTEXT))
                .startsWith("iha1.SM2.sm2-key.v2.");

        DefaultAsymmetricEncryptionService removedOld = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v2", true, Map.of("v2", material(RSA_V2))),
                "sm2-key", definition(SM2_ALGORITHM, "v2", true, Map.of("v2", material(SM2_V2)))));
        assertFailure(() -> removedOld.decryptText("rsa-key", oldRsa), CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> removedOld.decryptText("sm2-key", oldSm2), CryptoErrors.KEY_UNAVAILABLE.code());
    }

    @Test
    void rejectsTamperedHeaderAndPayloadForBothAlgorithms() {
        DefaultAsymmetricEncryptionService service = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v1", true, Map.of("v1", material(RSA_V1))),
                "sm2-key", definition(SM2_ALGORITHM, "v1", true, Map.of("v1", material(SM2_V1))),
                "other-key", definition(RSA_ALGORITHM, "v1", true, Map.of("v1", material(RSA_V2)))));

        for (String keyName : List.of("rsa-key", "sm2-key")) {
            String encrypted = service.encryptText(keyName, PLAINTEXT);
            String[] parts = encrypted.split("\\.", -1);

            String wrongKeyId = String.join(".", parts[0], parts[1], parts[2], "removed-v1", parts[4]);
            assertFailure(() -> service.decryptText(keyName, wrongKeyId), CryptoErrors.KEY_UNAVAILABLE.code());

            String wrongAlgorithm = String.join(".", parts[0], "OTHER_ALG", parts[2], parts[3], parts[4]);
            assertFailure(() -> service.decryptText(keyName, wrongAlgorithm),
                    CryptoErrors.ALGORITHM_UNSUPPORTED.code());

            String wrongKeyName = String.join(".", parts[0], parts[1], "other-key", parts[3], parts[4]);
            assertFailure(() -> service.decryptText(keyName, wrongKeyName), CryptoErrors.ENVELOPE_INVALID.code());
            assertFailure(() -> service.decryptText("other-key", encrypted), CryptoErrors.ENVELOPE_INVALID.code());

            assertFailure(() -> service.decryptText(keyName, tamperPayload(parts)), CryptoErrors.DECRYPT_FAILED.code());
        }
    }

    @Test
    void bindsKeyIdToHeaderForRsaEvenWhenVersionKeysReuseMaterial() {
        Map<String, AsymmetricKeyProperties.KeyMaterial> shared = new LinkedHashMap<>();
        shared.put("v1", material(RSA_V1));
        shared.put("v2", material(RSA_V1));
        DefaultAsymmetricEncryptionService service = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v1", true, shared)));
        String encrypted = service.encryptText("rsa-key", PLAINTEXT);
        String[] parts = encrypted.split("\\.", -1);

        String forged = String.join(".", parts[0], parts[1], parts[2], "v2", parts[4]);
        assertFailure(() -> service.decryptText("rsa-key", forged), CryptoErrors.DECRYPT_FAILED.code());
    }

    @Test
    void rejectsEmptyPlaintextUnknownKeysAndUnregisteredAlgorithms() {
        DefaultAsymmetricEncryptionService service = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v1", true, Map.of("v1", material(RSA_V1)))));

        assertFailure(() -> service.encryptText("rsa-key", ""), CryptoErrors.ENCRYPT_FAILED.code());
        assertFailure(() -> service.encryptText("rsa-key", null), CryptoErrors.ENCRYPT_FAILED.code());
        assertFailure(() -> service.encryptText("missing", "value"), CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> service.decryptText("rsa-key", ""), CryptoErrors.ENVELOPE_INVALID.code());
        assertFailure(() -> service.decryptText("rsa-key", null), CryptoErrors.ENVELOPE_INVALID.code());

        DefaultAsymmetricEncryptionService unknownAlgorithm = service(Map.of(
                "broken-key", definition("UNKNOWN_ALG", "v1", false, Map.of("v1", material(RSA_V1)))));
        assertFailure(() -> unknownAlgorithm.encryptText("broken-key", "value"),
                CryptoErrors.ALGORITHM_UNSUPPORTED.code());
    }

    @Test
    void rejectsInvalidOrMismatchedKeyMaterialOnUse() {
        DefaultAsymmetricEncryptionService mismatchedRsa = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v1", false,
                        Map.of("v1", material(RSA_V1.privateDer(), RSA_V2.publicDer())))));
        assertFailure(() -> mismatchedRsa.encryptText("rsa-key", PLAINTEXT), CryptoErrors.KEY_INVALID.code());

        DefaultAsymmetricEncryptionService mismatchedSm2 = service(Map.of(
                "sm2-key", definition(SM2_ALGORITHM, "v1", false,
                        Map.of("v1", material(SM2_V1.privateDer(), SM2_V2.publicDer())))));
        assertFailure(() -> mismatchedSm2.encryptText("sm2-key", PLAINTEXT), CryptoErrors.KEY_INVALID.code());

        AsymmetricKeyProperties.KeyMaterial invalidBase64 = new AsymmetricKeyProperties.KeyMaterial();
        invalidBase64.setPrivateKey("not-base64!");
        invalidBase64.setPublicKey("not-base64!");
        DefaultAsymmetricEncryptionService invalidMaterial = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v1", false, Map.of("v1", invalidBase64))));
        assertFailure(() -> invalidMaterial.encryptText("rsa-key", PLAINTEXT), CryptoErrors.KEY_INVALID.code());
    }

    @Test
    void errorMessagesDoNotLeakSecrets() {
        DefaultAsymmetricEncryptionService service = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v1", true, Map.of("v1", material(RSA_V1)))));
        String encrypted = service.encryptText("rsa-key", PLAINTEXT);
        String tampered = tamperPayload(encrypted.split("\\.", -1));

        CryptoException exception = catchCrypto(() -> service.decryptText("rsa-key", tampered));
        assertThat(exception.getCode()).isEqualTo(CryptoErrors.DECRYPT_FAILED.code());
        assertThat(exception.getMessage())
                .doesNotContain(PLAINTEXT)
                .doesNotContain(RSA_V1.privateKeyBase64())
                .doesNotContain(encrypted)
                .doesNotContain(tampered);
    }

    private void assertRoundTrip(DefaultAsymmetricEncryptionService service, String keyName, String prefix) {
        String first = service.encryptText(keyName, PLAINTEXT);
        String second = service.encryptText(keyName, PLAINTEXT);
        assertThat(first).startsWith(prefix).doesNotContain(PLAINTEXT);
        assertThat(first).isNotEqualTo(second);
        assertThat(service.decryptText(keyName, first)).isEqualTo(PLAINTEXT);
        assertThat(service.decryptText(keyName, second)).isEqualTo(PLAINTEXT);
    }

    private DefaultAsymmetricEncryptionService service(
            Map<String, AsymmetricKeyProperties.KeyDefinition> definitions) {
        AsymmetricKeyProperties properties = new AsymmetricKeyProperties();
        properties.setKeys(new LinkedHashMap<>(definitions));
        AsymmetricAlgorithmRegistry registry = new AsymmetricAlgorithmRegistry(List.of(
                new RsaOaepSha256Algorithm(), new Sm2EncryptionAlgorithm()));
        return new DefaultAsymmetricEncryptionService(new AsymmetricKeyRing(properties, registry), registry);
    }

    private AsymmetricKeyProperties.KeyDefinition definition(
            String algorithm, String activeKeyId, boolean required,
            Map<String, AsymmetricKeyProperties.KeyMaterial> materials) {
        AsymmetricKeyProperties.KeyDefinition definition = new AsymmetricKeyProperties.KeyDefinition();
        definition.setAlgorithm(algorithm);
        definition.setActiveKeyId(activeKeyId);
        definition.setRequired(required);
        definition.setMaterials(new LinkedHashMap<>(materials));
        return definition;
    }

    private AsymmetricKeyProperties.KeyMaterial material(KeyMaterial keyMaterial) {
        return material(keyMaterial.privateDer(), keyMaterial.publicDer());
    }

    private AsymmetricKeyProperties.KeyMaterial material(byte[] privateDer, byte[] publicDer) {
        AsymmetricKeyProperties.KeyMaterial material = new AsymmetricKeyProperties.KeyMaterial();
        material.setPrivateKey(Base64.getEncoder().encodeToString(privateDer));
        material.setPublicKey(Base64.getEncoder().encodeToString(publicDer));
        return material;
    }

    private String tamperPayload(String[] parts) {
        byte[] payload = Base64.getUrlDecoder().decode(parts[4]);
        byte[] tampered = Arrays.copyOf(payload, payload.length);
        tampered[payload.length - 1] ^= 0x01;
        return String.join(".", parts[0], parts[1], parts[2], parts[3],
                Base64.getUrlEncoder().withoutPadding().encodeToString(tampered));
    }

    private void assertFailure(Runnable action, String expectedCode) {
        assertThatThrownBy(action::run)
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(expectedCode);
    }

    private CryptoException catchCrypto(Runnable action) {
        try {
            action.run();
        } catch (CryptoException e) {
            return e;
        }
        throw new AssertionError("Expected CryptoException");
    }

    private static KeyMaterial rsaKeyMaterial(int bits) {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(bits);
            KeyPair keyPair = generator.generateKeyPair();
            return new KeyMaterial(keyPair.getPrivate().getEncoded(), keyPair.getPublic().getEncoded());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static KeyMaterial sm2KeyMaterial() {
        try {
            X9ECParameters parameters = GMNamedCurves.getByName("sm2p256v1");
            ECDomainParameters domain = new ECDomainParameters(parameters);
            ECKeyPairGenerator generator = new ECKeyPairGenerator();
            generator.init(new ECKeyGenerationParameters(domain, new SecureRandom()));
            AsymmetricCipherKeyPair keyPair = generator.generateKeyPair();
            byte[] privateDer = PrivateKeyInfoFactory.createPrivateKeyInfo(keyPair.getPrivate()).getEncoded();
            byte[] publicDer = SubjectPublicKeyInfoFactory
                    .createSubjectPublicKeyInfo(keyPair.getPublic()).getEncoded();
            return new KeyMaterial(privateDer, publicDer);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * 测试用 DER 编码密钥对材料。
     *
     * @param privateDer PKCS#8 DER 私钥
     * @param publicDer  X.509 SPKI DER 公钥
     * @author kewen
     * @since 2026-12-31
     */
    private record KeyMaterial(byte[] privateDer, byte[] publicDer) {

        private String privateKeyBase64() {
            return Base64.getEncoder().encodeToString(privateDer);
        }
    }
}
