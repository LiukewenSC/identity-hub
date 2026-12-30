package com.cu.identityhub.host.crypto.internal.symmetric;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.SymmetricAlgorithmRegistry;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.aes.Aes128GcmAlgorithm;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.aes.AesGcmAlgorithm;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.chacha.ChaCha20Poly1305Algorithm;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.sm4.Sm4GcmAlgorithm;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证统一文本加解密服务：信封字段、AAD 防篡改、版本轮转、跨密钥隔离与异常脱敏。
 *
 * @author kewen
 * @since 2026-12-30
 */
class DefaultSymmetricEncryptionServiceTest {

    private static final String KEY_DICT_V1 = key("0123456789abcdef0123456789abcdef");
    private static final String KEY_DICT_V2 = key("abcdef0123456789abcdef0123456789");
    private static final String KEY_SP_CODE = key("fedcba9876543210fedcba9876543210");
    private static final String KEY_16 = key("0123456789abcdef");
    private static final String PLAINTEXT = "super-secret-明文";

    @Test
    void encryptsWithEnvelopeAndDecryptsBack() {
        DefaultSymmetricEncryptionService service = service(activeDictionaryV2());

        String encrypted = service.encryptText("dictionary", PLAINTEXT);

        assertThat(encrypted).startsWith("ihc1.AES_256_GCM.dictionary.dict-v2.");
        assertThat(encrypted).doesNotContain(PLAINTEXT);
        assertThat(service.decryptText("dictionary", encrypted)).isEqualTo(PLAINTEXT);

        String first = service.encryptText("dictionary", PLAINTEXT);
        String second = service.encryptText("dictionary", PLAINTEXT);
        assertThat(first).isNotEqualTo(second);
        assertThat(service.decryptText("dictionary", first)).isEqualTo(PLAINTEXT);
        assertThat(service.decryptText("dictionary", second)).isEqualTo(PLAINTEXT);
    }

    @Test
    void keepsHistoricalVersionDecryptableAndFailsAfterRemoval() {
        DefaultSymmetricEncryptionService v1Service = service(activeDictionaryV1());
        String oldCiphertext = v1Service.encryptText("dictionary", PLAINTEXT);
        assertThat(oldCiphertext).startsWith("ihc1.AES_256_GCM.dictionary.dict-v1.");

        DefaultSymmetricEncryptionService rotated = service(activeDictionaryV2());
        assertThat(rotated.decryptText("dictionary", oldCiphertext)).isEqualTo(PLAINTEXT);
        assertThat(rotated.encryptText("dictionary", PLAINTEXT))
                .startsWith("ihc1.AES_256_GCM.dictionary.dict-v2.");

        Map<String, String> onlyV2 = Map.of("dict-v2", KEY_DICT_V2);
        DefaultSymmetricEncryptionService removedOld = service(Map.of(
                "dictionary", definition("AES_256_GCM", "dict-v2", false, onlyV2),
                "sp-code", definition("AES_256_GCM", "spcode-v1", true, Map.of("spcode-v1", KEY_SP_CODE))));
        assertFailure(() -> removedOld.decryptText("dictionary", oldCiphertext),
                CryptoErrors.KEY_UNAVAILABLE.code());
    }

    @Test
    void rejectsTamperedHeaderAndPayload() {
        DefaultSymmetricEncryptionService service = service(activeDictionaryV2());
        String encrypted = service.encryptText("dictionary", PLAINTEXT);
        String[] parts = encrypted.split("\\.", -1);

        String wrongKeyName = String.join(".", "ihc1", parts[1], "sp-code", parts[3], parts[4]);
        assertFailure(() -> service.decryptText("sp-code", wrongKeyName), CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> service.decryptText("dictionary", wrongKeyName), CryptoErrors.ENVELOPE_INVALID.code());

        String wrongAlgorithm = String.join(".", "ihc1", "OTHER_ALG", parts[2], parts[3], parts[4]);
        assertFailure(() -> service.decryptText("dictionary", wrongAlgorithm), CryptoErrors.ALGORITHM_UNSUPPORTED.code());

        String wrongKeyId = String.join(".", "ihc1", parts[1], parts[2], "removed-v1", parts[4]);
        assertFailure(() -> service.decryptText("dictionary", wrongKeyId), CryptoErrors.KEY_UNAVAILABLE.code());

        String payload = parts[4];
        char first = payload.charAt(0);
        char replacement = first == 'A' ? 'B' : 'A';
        String tamperedPayload = replacement + payload.substring(1);
        String tampered = String.join(".", parts[0], parts[1], parts[2], parts[3], tamperedPayload);
        assertFailure(() -> service.decryptText("dictionary", tampered), CryptoErrors.DECRYPT_FAILED.code());
    }

    @Test
    void headerIsBoundAsAadEvenWhenVersionKeysReuseMaterial() {
        Map<String, String> sharedMaterial = new LinkedHashMap<>();
        sharedMaterial.put("dict-v1", KEY_DICT_V1);
        sharedMaterial.put("dict-v2", KEY_DICT_V1);
        DefaultSymmetricEncryptionService service = service(Map.of(
                "dictionary", definition("AES_256_GCM", "dict-v1", false, sharedMaterial),
                "sp-code", definition("AES_256_GCM", "spcode-v1", true, Map.of("spcode-v1", KEY_SP_CODE))));
        String encrypted = service.encryptText("dictionary", PLAINTEXT);
        String[] parts = encrypted.split("\\.", -1);
        String forged = String.join(".", parts[0], parts[1], parts[2], "dict-v2", parts[4]);

        assertFailure(() -> service.decryptText("dictionary", forged), CryptoErrors.DECRYPT_FAILED.code());
    }

    @Test
    void isolatesLogicalKeysAndRejectsEmptyPlaintext() {
        DefaultSymmetricEncryptionService service = service(activeDictionaryV2());
        String spCodeEnvelope = service.encryptText("sp-code", "payload");
        assertThat(spCodeEnvelope).startsWith("ihc1.AES_256_GCM.sp-code.spcode-v1.");
        assertThat(service.decryptText("sp-code", spCodeEnvelope)).isEqualTo("payload");
        assertFailure(() -> service.decryptText("dictionary", spCodeEnvelope), CryptoErrors.ENVELOPE_INVALID.code());

        assertFailure(() -> service.encryptText("dictionary", ""), CryptoErrors.ENCRYPT_FAILED.code());
        assertFailure(() -> service.encryptText("dictionary", null), CryptoErrors.ENCRYPT_FAILED.code());
        assertFailure(() -> service.encryptText("unknown", "value"), CryptoErrors.KEY_UNAVAILABLE.code());
    }

    @Test
    void newAlgorithmsUseEnvelopeAndDecryptBack() {
        Map<String, SymmetricKeyProperties.KeyDefinition> definitions = new LinkedHashMap<>();
        definitions.put("dictionary",
                definition("AES_256_GCM", "dict-v1", false, Map.of("dict-v1", KEY_DICT_V1)));
        definitions.put("sp-code",
                definition("AES_256_GCM", "spcode-v1", true, Map.of("spcode-v1", KEY_SP_CODE)));
        definitions.put("aes128-key",
                definition("AES_128_GCM", "a128-v1", true, Map.of("a128-v1", KEY_16)));
        definitions.put("sm4-key",
                definition("SM4_GCM", "sm4-v1", true, Map.of("sm4-v1", KEY_16)));
        definitions.put("chacha-key",
                definition("CHACHA20_POLY1305", "ch-v1", true, Map.of("ch-v1", KEY_DICT_V1)));
        DefaultSymmetricEncryptionService service = service(definitions);

        assertNewAlgorithmRoundTrip(service, "aes128-key", "ihc1.AES_128_GCM.aes128-key.a128-v1.");
        assertNewAlgorithmRoundTrip(service, "sm4-key", "ihc1.SM4_GCM.sm4-key.sm4-v1.");
        assertNewAlgorithmRoundTrip(service, "chacha-key", "ihc1.CHACHA20_POLY1305.chacha-key.ch-v1.");
        assertThat(service.encryptText("dictionary", PLAINTEXT))
                .startsWith("ihc1.AES_256_GCM.dictionary.dict-v1.");
    }

    @Test
    void newAlgorithmsRejectTamperedHeaderPayloadAndCrossKeyUse() {
        Map<String, SymmetricKeyProperties.KeyDefinition> definitions = new LinkedHashMap<>();
        definitions.put("sm4-a", definition("SM4_GCM", "v1", true, Map.of("v1", KEY_16)));
        definitions.put("sm4-b", definition("SM4_GCM", "v1", true, Map.of("v1", KEY_16)));
        definitions.put("aes128", definition("AES_128_GCM", "v1", true, Map.of("v1", KEY_16)));
        definitions.put("chacha", definition("CHACHA20_POLY1305", "v1", true, Map.of("v1", KEY_DICT_V1)));
        DefaultSymmetricEncryptionService service = service(definitions);

        assertTamperFailures(service, "sm4-a", "ihc1.SM4_GCM.sm4-a.v1.");
        assertTamperFailures(service, "aes128", "ihc1.AES_128_GCM.aes128.v1.");
        assertTamperFailures(service, "chacha", "ihc1.CHACHA20_POLY1305.chacha.v1.");

        String envelope = service.encryptText("sm4-a", PLAINTEXT);
        assertFailure(() -> service.decryptText("sm4-b", envelope), CryptoErrors.ENVELOPE_INVALID.code());
    }

    private void assertNewAlgorithmRoundTrip(DefaultSymmetricEncryptionService service, String keyName, String prefix) {
        String first = service.encryptText(keyName, PLAINTEXT);
        String second = service.encryptText(keyName, PLAINTEXT);
        assertThat(first).startsWith(prefix).isNotEqualTo(second).doesNotContain(PLAINTEXT);
        assertThat(service.decryptText(keyName, first)).isEqualTo(PLAINTEXT);
        assertThat(service.decryptText(keyName, second)).isEqualTo(PLAINTEXT);
    }

    private void assertTamperFailures(DefaultSymmetricEncryptionService service, String keyName, String prefix) {
        String encrypted = service.encryptText(keyName, PLAINTEXT);
        assertThat(encrypted).startsWith(prefix);
        String[] parts = encrypted.split("\\.", -1);

        String payload = parts[4];
        String tamperedPayload = (payload.charAt(0) == 'A' ? 'B' : 'A') + payload.substring(1);
        String tampered = String.join(".", parts[0], parts[1], parts[2], parts[3], tamperedPayload);
        assertFailure(() -> service.decryptText(keyName, tampered), CryptoErrors.DECRYPT_FAILED.code());

        String wrongAlgorithm = String.join(".", parts[0], "OTHER_ALG", parts[2], parts[3], parts[4]);
        assertFailure(() -> service.decryptText(keyName, wrongAlgorithm), CryptoErrors.ALGORITHM_UNSUPPORTED.code());

        String wrongKeyId = String.join(".", parts[0], parts[1], parts[2], "removed-v1", parts[4]);
        assertFailure(() -> service.decryptText(keyName, wrongKeyId), CryptoErrors.KEY_UNAVAILABLE.code());
    }

    @Test
    void errorMessagesDoNotLeakSecrets() {
        DefaultSymmetricEncryptionService service = service(activeDictionaryV2());
        String encrypted = service.encryptText("dictionary", PLAINTEXT);
        String tampered = encrypted.substring(0, encrypted.length() - 2) + "AA";

        CryptoException exception = catchCrypto(() -> service.decryptText("dictionary", tampered));
        assertThat(exception.getCode()).isEqualTo(CryptoErrors.DECRYPT_FAILED.code());
        assertThat(exception.getMessage())
                .doesNotContain(PLAINTEXT)
                .doesNotContain(KEY_DICT_V2)
                .doesNotContain(encrypted)
                .doesNotContain(tampered);
    }

    private DefaultSymmetricEncryptionService service(Map<String, SymmetricKeyProperties.KeyDefinition> definitions) {
        SymmetricKeyProperties properties = new SymmetricKeyProperties();
        properties.setKeys(new LinkedHashMap<>(definitions));
        SymmetricAlgorithmRegistry registry = new SymmetricAlgorithmRegistry(List.of(
                new AesGcmAlgorithm(), new Aes128GcmAlgorithm(), new Sm4GcmAlgorithm(),
                new ChaCha20Poly1305Algorithm()));
        return new DefaultSymmetricEncryptionService(new SymmetricKeyRing(properties, registry), registry);
    }

    private Map<String, SymmetricKeyProperties.KeyDefinition> activeDictionaryV1() {
        return definitions("dict-v1", Map.of("dict-v1", KEY_DICT_V1));
    }

    private Map<String, SymmetricKeyProperties.KeyDefinition> activeDictionaryV2() {
        Map<String, String> materials = new LinkedHashMap<>();
        materials.put("dict-v1", KEY_DICT_V1);
        materials.put("dict-v2", KEY_DICT_V2);
        return definitions("dict-v2", materials);
    }

    private Map<String, SymmetricKeyProperties.KeyDefinition> definitions(String activeKeyId,
                                                                       Map<String, String> dictionaryMaterials) {
        Map<String, SymmetricKeyProperties.KeyDefinition> definitions = new LinkedHashMap<>();
        definitions.put("dictionary",
                definition("AES_256_GCM", activeKeyId, false, dictionaryMaterials));
        definitions.put("sp-code",
                definition("AES_256_GCM", "spcode-v1", true, Map.of("spcode-v1", KEY_SP_CODE)));
        return definitions;
    }

    private SymmetricKeyProperties.KeyDefinition definition(String algorithm, String activeKeyId, boolean required,
                                                          Map<String, String> materials) {
        SymmetricKeyProperties.KeyDefinition definition = new SymmetricKeyProperties.KeyDefinition();
        definition.setAlgorithm(algorithm);
        definition.setActiveKeyId(activeKeyId);
        definition.setRequired(required);
        definition.setMaterials(new LinkedHashMap<>(materials));
        return definition;
    }

    private CryptoException catchCrypto(Runnable action) {
        try {
            action.run();
        } catch (CryptoException e) {
            return e;
        }
        throw new AssertionError("Expected CryptoException");
    }

    private void assertFailure(Runnable action, String expectedCode) {
        assertThatThrownBy(action::run)
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(expectedCode);
    }

    private static String key(String raw) {
        return Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }
}
