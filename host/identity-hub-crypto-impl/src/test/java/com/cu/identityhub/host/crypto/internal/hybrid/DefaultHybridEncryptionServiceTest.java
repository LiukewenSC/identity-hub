package com.cu.identityhub.host.crypto.internal.hybrid;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import com.cu.identityhub.host.crypto.internal.asymmetric.AsymmetricKeyProperties;
import com.cu.identityhub.host.crypto.internal.asymmetric.AsymmetricKeyRing;
import com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmProvider;
import com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmRegistry;
import com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.AsymmetricKeyPair;
import com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.rsa.RsaOaepSha256Algorithm;
import com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.sm2.Sm2EncryptionAlgorithm;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.SymmetricAlgorithmRegistry;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.aes.Aes128GcmAlgorithm;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.aes.AesGcmAlgorithm;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.chacha.ChaCha20Poly1305Algorithm;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.sm4.Sm4GcmAlgorithm;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证混合文本加解密服务：ihh1 信封、DEK 长度校验、内容算法配置与切换、版本轮转、篡改失败与脱敏。
 *
 * @author kewen
 * @since 2026-12-31
 */
class DefaultHybridEncryptionServiceTest {

    private static final String RSA_ALGORITHM = "RSA_OAEP_SHA256";
    private static final String SM2_ALGORITHM = "SM2";
    private static final String PLAINTEXT = "hybrid-secret-明文";
    private static final String LONG_PLAINTEXT = "hybrid-long-secret-明文-" + "x".repeat(220);
    private static final List<String> CONTENT_ALGORITHMS =
            List.of("AES_256_GCM", "AES_128_GCM", "SM4_GCM", "CHACHA20_POLY1305");

    private static final KeyMaterial RSA_V1 = rsaKeyMaterial();
    private static final KeyMaterial RSA_V2 = rsaKeyMaterial();
    private static final KeyMaterial SM2_V1 = sm2KeyMaterial();
    private static final KeyMaterial SM2_V2 = sm2KeyMaterial();

    @Test
    void encryptsWithDefaultAes256GcmForBothWrapAlgorithms() {
        DefaultHybridEncryptionService service = service(baseDefinitions());

        assertRoundTrip(service, "rsa-key", "ihh1.RSA_OAEP_SHA256.AES_256_GCM.rsa-key.v1.");
        assertRoundTrip(service, "sm2-key", "ihh1.SM2.AES_256_GCM.sm2-key.v1.");
    }

    @Test
    void supportsEveryRegisteredContentAlgorithmForBothWrapAlgorithms() {
        for (String contentAlgorithm : CONTENT_ALGORITHMS) {
            DefaultHybridEncryptionService service = service(
                    baseDefinitions(), Map.of("rsa-key", contentAlgorithm, "sm2-key", contentAlgorithm));

            assertRoundTrip(service, "rsa-key",
                    "ihh1.RSA_OAEP_SHA256." + contentAlgorithm + ".rsa-key.v1.");
            assertRoundTrip(service, "sm2-key",
                    "ihh1.SM2." + contentAlgorithm + ".sm2-key.v1.");
        }
    }

    @Test
    void encryptsPlaintextLongerThanRsaSingleBlockLimit() {
        DefaultHybridEncryptionService service = service(baseDefinitions());

        String encrypted = service.encryptText("rsa-key", LONG_PLAINTEXT);

        assertThat(encrypted).startsWith("ihh1.RSA_OAEP_SHA256.AES_256_GCM.rsa-key.v1.");
        assertThat(service.decryptText("rsa-key", encrypted)).isEqualTo(LONG_PLAINTEXT);
    }

    @Test
    void keepsHistoricalVersionsDecryptableAndFailsAfterRemoval() {
        DefaultHybridEncryptionService v1Only = service(baseDefinitions());
        String oldRsa = v1Only.encryptText("rsa-key", PLAINTEXT);
        String oldSm2 = v1Only.encryptText("sm2-key", PLAINTEXT);

        Map<String, AsymmetricKeyProperties.KeyMaterial> rsaMaterials = new LinkedHashMap<>();
        rsaMaterials.put("v1", material(RSA_V1));
        rsaMaterials.put("v2", material(RSA_V2));
        Map<String, AsymmetricKeyProperties.KeyMaterial> sm2Materials = new LinkedHashMap<>();
        sm2Materials.put("v1", material(SM2_V1));
        sm2Materials.put("v2", material(SM2_V2));
        DefaultHybridEncryptionService rotated = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v2", true, rsaMaterials),
                "sm2-key", definition(SM2_ALGORITHM, "v2", true, sm2Materials)));

        assertThat(rotated.decryptText("rsa-key", oldRsa)).isEqualTo(PLAINTEXT);
        assertThat(rotated.decryptText("sm2-key", oldSm2)).isEqualTo(PLAINTEXT);
        assertThat(rotated.encryptText("rsa-key", PLAINTEXT))
                .startsWith("ihh1.RSA_OAEP_SHA256.AES_256_GCM.rsa-key.v2.");
        assertThat(rotated.encryptText("sm2-key", PLAINTEXT))
                .startsWith("ihh1.SM2.AES_256_GCM.sm2-key.v2.");

        DefaultHybridEncryptionService removedOld = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v2", true, Map.of("v2", material(RSA_V2))),
                "sm2-key", definition(SM2_ALGORITHM, "v2", true, Map.of("v2", material(SM2_V2)))));
        assertFailure(() -> removedOld.decryptText("rsa-key", oldRsa), CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> removedOld.decryptText("sm2-key", oldSm2), CryptoErrors.KEY_UNAVAILABLE.code());
    }

    @Test
    void switchingContentAlgorithmKeepsOldCiphertextDecryptable() {
        DefaultHybridEncryptionService aesService = service(baseDefinitions());
        String oldRsa = aesService.encryptText("rsa-key", PLAINTEXT);
        String oldSm2 = aesService.encryptText("sm2-key", PLAINTEXT);

        DefaultHybridEncryptionService sm4Service = service(
                baseDefinitions(), Map.of("rsa-key", "SM4_GCM", "sm2-key", "SM4_GCM"));

        assertThat(sm4Service.decryptText("rsa-key", oldRsa)).isEqualTo(PLAINTEXT);
        assertThat(sm4Service.decryptText("sm2-key", oldSm2)).isEqualTo(PLAINTEXT);
        String newRsa = sm4Service.encryptText("rsa-key", PLAINTEXT);
        String newSm2 = sm4Service.encryptText("sm2-key", PLAINTEXT);
        assertThat(newRsa).startsWith("ihh1.RSA_OAEP_SHA256.SM4_GCM.rsa-key.v1.");
        assertThat(newSm2).startsWith("ihh1.SM2.SM4_GCM.sm2-key.v1.");
        assertThat(sm4Service.decryptText("rsa-key", newRsa)).isEqualTo(PLAINTEXT);
        assertThat(sm4Service.decryptText("sm2-key", newSm2)).isEqualTo(PLAINTEXT);
    }

    @Test
    void rejectsTamperedHeaderPayloadAndLengthPrefixForBothAlgorithms() {
        Map<String, AsymmetricKeyProperties.KeyDefinition> definitions = new LinkedHashMap<>(baseDefinitions());
        definitions.put("other-rsa", definition(RSA_ALGORITHM, "v1", true, Map.of("v1", material(RSA_V2))));
        definitions.put("other-sm2", definition(SM2_ALGORITHM, "v1", true, Map.of("v1", material(SM2_V2))));
        DefaultHybridEncryptionService service = service(definitions);

        for (String[] pair : List.of(new String[] {"rsa-key", "other-rsa"}, new String[] {"sm2-key", "other-sm2"})) {
            String keyName = pair[0];
            String otherKeyName = pair[1];
            String encrypted = service.encryptText(keyName, LONG_PLAINTEXT);

            assertFailure(() -> service.decryptText(keyName, replaceSegment(encrypted, 4, "removed-v1")),
                    CryptoErrors.KEY_UNAVAILABLE.code());
            assertFailure(() -> service.decryptText(keyName, replaceSegment(encrypted, 1, "OTHER_ALG")),
                    CryptoErrors.ALGORITHM_UNSUPPORTED.code());
            assertFailure(() -> service.decryptText(keyName, replaceSegment(encrypted, 2, "UNKNOWN_ALG")),
                    CryptoErrors.ALGORITHM_UNSUPPORTED.code());
            assertFailure(() -> service.decryptText(keyName, replaceSegment(encrypted, 2, "AES_128_GCM")),
                    CryptoErrors.DECRYPT_FAILED.code());
            assertFailure(() -> service.decryptText(keyName, replaceSegment(encrypted, 3, otherKeyName)),
                    CryptoErrors.ENVELOPE_INVALID.code());
            assertFailure(() -> service.decryptText(otherKeyName, encrypted),
                    CryptoErrors.ENVELOPE_INVALID.code());
            boolean isRsa = RSA_ALGORITHM.equals(definitions.get(keyName).getAlgorithm());
            if (isRsa) {
                assertFailure(() -> service.decryptText("other-rsa", replaceSegment(encrypted, 3, "other-rsa")),
                        CryptoErrors.DECRYPT_FAILED.code());
            } else {
                assertFailure(() -> service.decryptText("other-sm2", replaceSegment(encrypted, 3, "other-sm2")),
                        CryptoErrors.DECRYPT_FAILED.code());
            }

            assertFailure(() -> service.decryptText(keyName, tamperWrappedDek(encrypted)),
                    CryptoErrors.DECRYPT_FAILED.code());
            assertFailure(() -> service.decryptText(keyName, tamperSymmetricByte(encrypted, 0)),
                    CryptoErrors.DECRYPT_FAILED.code());
            HybridEnvelopeCodec.ParsedEnvelope parsed = HybridEnvelopeCodec.decode(encrypted);
            int middle = parsed.symmetricPayload().length / 2;
            assertFailure(() -> service.decryptText(keyName, tamperSymmetricByte(encrypted, middle)),
                    CryptoErrors.DECRYPT_FAILED.code());
            assertFailure(() -> service.decryptText(keyName,
                            tamperSymmetricByte(encrypted, parsed.symmetricPayload().length - 1)),
                    CryptoErrors.DECRYPT_FAILED.code());

            assertFailure(() -> service.decryptText(keyName, replaceRawWrappedLength(encrypted, 0)),
                    CryptoErrors.ENVELOPE_INVALID.code());
            assertFailure(() -> service.decryptText(keyName,
                            replaceRawWrappedLength(encrypted, HybridEnvelopeCodec.MAX_WRAPPED_DEK_LENGTH_BYTES)),
                    CryptoErrors.ENVELOPE_INVALID.code());
            assertFailure(() -> service.decryptText(keyName,
                            replaceRawWrappedLength(encrypted, parsed.wrappedDek().length - 1)),
                    CryptoErrors.DECRYPT_FAILED.code());
        }
    }

    @Test
    void rejectsEmptyPlaintextInvalidEnvelopeAndUnknownKeys() {
        DefaultHybridEncryptionService service = service(baseDefinitions());

        assertFailure(() -> service.encryptText("rsa-key", ""), CryptoErrors.ENCRYPT_FAILED.code());
        assertFailure(() -> service.encryptText("rsa-key", null), CryptoErrors.ENCRYPT_FAILED.code());
        assertFailure(() -> service.encryptText("missing", PLAINTEXT), CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> service.decryptText("rsa-key", ""), CryptoErrors.ENVELOPE_INVALID.code());
        assertFailure(() -> service.decryptText("rsa-key", null), CryptoErrors.ENVELOPE_INVALID.code());
        assertFailure(() -> service.decryptText("rsa-key",
                "iha1.RSA_OAEP_SHA256.rsa-key.v1.AQIDBA"), CryptoErrors.ENVELOPE_INVALID.code());
        assertFailure(() -> service.decryptText("rsa-key",
                "ihc1.AES_256_GCM.dictionary.dict-v1.AQIDBA"), CryptoErrors.ENVELOPE_INVALID.code());
    }

    @Test
    void rejectsInvalidHybridConfigurationAtStartup() {
        Map<String, AsymmetricKeyProperties.KeyDefinition> definitions = baseDefinitions();

        assertFailure(() -> service(definitions, Map.of("missing", "AES_256_GCM")),
                CryptoErrors.CONFIG_INVALID.code());
        assertFailure(() -> service(definitions, Map.of("rsa-key", "UNKNOWN_ALG")),
                CryptoErrors.CONFIG_INVALID.code());
        assertFailure(() -> service(definitions, Map.of("rsa-key", "bad alg")),
                CryptoErrors.CONFIG_INVALID.code());
        assertFailure(() -> service(definitions, Map.of("bad key!", "AES_256_GCM")),
                CryptoErrors.CONFIG_INVALID.code());
        assertFailure(() -> new DefaultHybridEncryptionService(null,
                new AsymmetricKeyRing(asymmetricProperties(definitions),
                        new AsymmetricAlgorithmRegistry(List.of(new RsaOaepSha256Algorithm(),
                                new Sm2EncryptionAlgorithm()))),
                new AsymmetricAlgorithmRegistry(List.of(new RsaOaepSha256Algorithm(),
                        new Sm2EncryptionAlgorithm())),
                new SymmetricAlgorithmRegistry(List.of(new AesGcmAlgorithm()))),
                CryptoErrors.CONFIG_INVALID.code());
    }

    @Test
    void rejectsDekLengthMismatchReturnedByWrapProvider() {
        Map<String, AsymmetricKeyProperties.KeyDefinition> definitions = Map.of(
                "bad-wrap", definition("SHORT_DEK_WRAP", "v1", false,
                        Map.of("v1", materialBase64(base64("KEY1"), base64("KEY1")))));
        List<AsymmetricAlgorithmProvider> providers = new ArrayList<>();
        providers.add(new RsaOaepSha256Algorithm());
        providers.add(new Sm2EncryptionAlgorithm());
        providers.add(new ShortDekWrapProvider());
        DefaultHybridEncryptionService service = serviceWithProviders(
                definitions, Map.of("bad-wrap", "AES_256_GCM"), providers);

        String encrypted = service.encryptText("bad-wrap", PLAINTEXT);
        assertThat(encrypted).startsWith("ihh1.SHORT_DEK_WRAP.AES_256_GCM.bad-wrap.v1.");
        assertFailure(() -> service.decryptText("bad-wrap", encrypted), CryptoErrors.DECRYPT_FAILED.code());
    }

    @Test
    void rejectsInvalidKeyMaterialOnUse() {
        DefaultHybridEncryptionService service = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v1", false,
                        Map.of("v1", material(RSA_V1.privateDer(), RSA_V2.publicDer())))));

        assertFailure(() -> service.encryptText("rsa-key", PLAINTEXT), CryptoErrors.KEY_INVALID.code());
    }

    @Test
    void errorMessagesDoNotLeakSecrets() {
        DefaultHybridEncryptionService service = service(baseDefinitions());
        String encrypted = service.encryptText("rsa-key", PLAINTEXT);
        String tampered = tamperSymmetricByte(encrypted, 0);

        CryptoException exception = catchCrypto(() -> service.decryptText("rsa-key", tampered));
        assertThat(exception.getCode()).isEqualTo(CryptoErrors.DECRYPT_FAILED.code());
        assertThat(exception.getMessage())
                .doesNotContain(PLAINTEXT)
                .doesNotContain(RSA_V1.privateKeyBase64())
                .doesNotContain(encrypted)
                .doesNotContain(tampered);
    }

    private void assertRoundTrip(DefaultHybridEncryptionService service, String keyName, String prefix) {
        String first = service.encryptText(keyName, PLAINTEXT);
        String second = service.encryptText(keyName, PLAINTEXT);
        assertThat(first).startsWith(prefix).doesNotContain(PLAINTEXT);
        assertThat(first).isNotEqualTo(second);
        assertThat(service.decryptText(keyName, first)).isEqualTo(PLAINTEXT);
        assertThat(service.decryptText(keyName, second)).isEqualTo(PLAINTEXT);
    }

    private Map<String, AsymmetricKeyProperties.KeyDefinition> baseDefinitions() {
        Map<String, AsymmetricKeyProperties.KeyDefinition> definitions = new LinkedHashMap<>();
        definitions.put("rsa-key",
                definition(RSA_ALGORITHM, "v1", true, Map.of("v1", material(RSA_V1))));
        definitions.put("sm2-key",
                definition(SM2_ALGORITHM, "v1", true, Map.of("v1", material(SM2_V1))));
        return definitions;
    }

    private DefaultHybridEncryptionService service(
            Map<String, AsymmetricKeyProperties.KeyDefinition> definitions) {
        return service(definitions, Map.of());
    }

    private DefaultHybridEncryptionService service(
            Map<String, AsymmetricKeyProperties.KeyDefinition> definitions,
            Map<String, String> contentAlgorithms) {
        return serviceWithProviders(definitions, contentAlgorithms,
                List.of(new RsaOaepSha256Algorithm(), new Sm2EncryptionAlgorithm()));
    }

    private AsymmetricKeyProperties asymmetricProperties(
            Map<String, AsymmetricKeyProperties.KeyDefinition> definitions) {
        AsymmetricKeyProperties asymmetricProperties = new AsymmetricKeyProperties();
        asymmetricProperties.setKeys(new LinkedHashMap<>(definitions));
        return asymmetricProperties;
    }

    private DefaultHybridEncryptionService serviceWithProviders(
            Map<String, AsymmetricKeyProperties.KeyDefinition> definitions,
            Map<String, String> contentAlgorithms,
            List<AsymmetricAlgorithmProvider> asymmetricProviders) {
        AsymmetricKeyProperties asymmetricProperties = asymmetricProperties(definitions);
        AsymmetricAlgorithmRegistry asymmetricRegistry = new AsymmetricAlgorithmRegistry(asymmetricProviders);
        AsymmetricKeyRing keyRing = new AsymmetricKeyRing(asymmetricProperties, asymmetricRegistry);

        HybridKeyProperties hybridProperties = new HybridKeyProperties();
        Map<String, HybridKeyProperties.KeyDefinition> hybridDefinitions = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : contentAlgorithms.entrySet()) {
            HybridKeyProperties.KeyDefinition definition = new HybridKeyProperties.KeyDefinition();
            definition.setContentAlgorithm(entry.getValue());
            hybridDefinitions.put(entry.getKey(), definition);
        }
        hybridProperties.setKeys(hybridDefinitions);

        SymmetricAlgorithmRegistry symmetricRegistry = new SymmetricAlgorithmRegistry(List.of(
                new AesGcmAlgorithm(), new Aes128GcmAlgorithm(), new Sm4GcmAlgorithm(),
                new ChaCha20Poly1305Algorithm()));
        return new DefaultHybridEncryptionService(hybridProperties, keyRing,
                asymmetricRegistry, symmetricRegistry);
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
        return materialBase64(Base64.getEncoder().encodeToString(privateDer),
                Base64.getEncoder().encodeToString(publicDer));
    }

    private AsymmetricKeyProperties.KeyMaterial materialBase64(String privateKey, String publicKey) {
        AsymmetricKeyProperties.KeyMaterial material = new AsymmetricKeyProperties.KeyMaterial();
        material.setPrivateKey(privateKey);
        material.setPublicKey(publicKey);
        return material;
    }

    private String replaceSegment(String envelope, int index, String value) {
        String[] parts = envelope.split("\\.", -1);
        parts[index] = value;
        return String.join(".", parts);
    }

    private String tamperWrappedDek(String envelope) {
        HybridEnvelopeCodec.ParsedEnvelope parsed = HybridEnvelopeCodec.decode(envelope);
        byte[] wrapped = Arrays.copyOf(parsed.wrappedDek(), parsed.wrappedDek().length);
        wrapped[wrapped.length - 1] ^= 0x01;
        return HybridEnvelopeCodec.encode(parsed.wrapAlgorithm(), parsed.contentAlgorithm(),
                parsed.keyName(), parsed.keyId(), wrapped, parsed.symmetricPayload());
    }

    private String tamperSymmetricByte(String envelope, int index) {
        HybridEnvelopeCodec.ParsedEnvelope parsed = HybridEnvelopeCodec.decode(envelope);
        byte[] symmetric = Arrays.copyOf(parsed.symmetricPayload(), parsed.symmetricPayload().length);
        symmetric[index] ^= 0x01;
        return HybridEnvelopeCodec.encode(parsed.wrapAlgorithm(), parsed.contentAlgorithm(),
                parsed.keyName(), parsed.keyId(), parsed.wrappedDek(), symmetric);
    }

    private String replaceRawWrappedLength(String envelope, int newLength) {
        String[] parts = envelope.split("\\.", -1);
        byte[] payload = Base64.getUrlDecoder().decode(parts[5]);
        payload[0] = (byte) ((newLength >>> 8) & 0xFF);
        payload[1] = (byte) (newLength & 0xFF);
        parts[5] = Base64.getUrlEncoder().withoutPadding().encodeToString(payload);
        return String.join(".", parts);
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

    private static String base64(String raw) {
        return Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private static KeyMaterial rsaKeyMaterial() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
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
     * 测试用异常封装算法：加密正常返回 DEK，解密故意返回固定 16 字节错误 DEK 以触发长度校验。
     *
     * @author kewen
     * @since 2026-12-31
     */
    private static final class ShortDekWrapProvider implements AsymmetricAlgorithmProvider {

        @Override
        public String algorithmId() {
            return "SHORT_DEK_WRAP";
        }

        @Override
        public AsymmetricKeyPair parseKeyPair(byte[] privateKeyDer, byte[] publicKeyDer) {
            if (privateKeyDer == null || publicKeyDer == null
                    || privateKeyDer.length == 0 || publicKeyDer.length == 0) {
                throw new CryptoException(CryptoErrors.KEY_INVALID, "key material is invalid");
            }
            return new FakeKeyPair();
        }

        @Override
        public byte[] encrypt(AsymmetricKeyPair keyPair, byte[] plaintext, byte[] headerBytes) {
            return plaintext;
        }

        @Override
        public byte[] decrypt(AsymmetricKeyPair keyPair, byte[] ciphertext, byte[] headerBytes) {
            return new byte[16];
        }
    }

    /**
     * 测试用伪非对称密钥对载体。
     *
     * @author kewen
     * @since 2026-12-31
     */
    private static final class FakeKeyPair implements AsymmetricKeyPair {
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
