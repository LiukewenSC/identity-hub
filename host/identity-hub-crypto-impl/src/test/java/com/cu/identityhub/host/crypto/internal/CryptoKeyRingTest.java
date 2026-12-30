package com.cu.identityhub.host.crypto.internal;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import com.cu.identityhub.host.crypto.internal.algorithm.symmetric.SymmetricAlgorithmRegistry;
import com.cu.identityhub.host.crypto.internal.algorithm.symmetric.aes.AesGcmAlgorithm;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证密钥环的配置校验、required 启动校验、版本轮转、跨密钥隔离与非法材料处理。
 *
 * @author kewen
 * @since 2026-12-30
 */
class CryptoKeyRingTest {

    private static final String KEY_V1 = key("0123456789abcdef0123456789abcdef");
    private static final String KEY_V2 = key("abcdef0123456789abcdef0123456789");
    private static final String KEY_SP_CODE = key("fedcba9876543210fedcba9876543210");

    private final SymmetricAlgorithmRegistry registry =
            new SymmetricAlgorithmRegistry(List.of(new AesGcmAlgorithm()));

    @Test
    void optionalKeyCanBeMissingUntilUsed() {
        CryptoKeyRing keyRing = new CryptoKeyRing(properties(Map.of(
                "dictionary", definition("AES_256_GCM", "dict-v1", false, Map.of("dict-v1", "")))), registry);

        assertThatThrownBy(() -> keyRing.activeKey("dictionary"))
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(CryptoErrors.KEY_UNAVAILABLE.code());
        assertThatThrownBy(() -> keyRing.activeKey("missing"))
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(CryptoErrors.KEY_UNAVAILABLE.code());
    }

    @Test
    void requiredKeyIsValidatedAtStartup() {
        assertStartupFailure(properties(Map.of(
                "sp-code", definition("AES_256_GCM", "spcode-v1", true, Map.of("spcode-v1", "")))),
                CryptoErrors.KEY_UNAVAILABLE.code());
        assertStartupFailure(properties(Map.of(
                "sp-code", definition("AES_256_GCM", "spcode-v1", true, Map.of("spcode-v1", "not-base64!")))),
                CryptoErrors.KEY_INVALID.code());
        assertStartupFailure(properties(Map.of(
                "sp-code", definition("AES_256_GCM", "spcode-v1", true,
                        Map.of("spcode-v1", Base64.getEncoder().encodeToString(new byte[16]))))),
                CryptoErrors.KEY_INVALID.code());
        assertStartupFailure(properties(Map.of(
                "sp-code", definition("UNKNOWN_ALG", "spcode-v1", true, Map.of("spcode-v1", KEY_SP_CODE)))),
                CryptoErrors.ALGORITHM_UNSUPPORTED.code());
    }

    @Test
    void optionalKeyInvalidMaterialFailsLazily() {
        CryptoKeyRing keyRing = new CryptoKeyRing(properties(Map.of(
                "dictionary", definition("AES_256_GCM", "dict-v1", false, Map.of("dict-v1", "not-base64!")))), registry);

        assertThatThrownBy(() -> keyRing.activeKey("dictionary"))
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(CryptoErrors.KEY_INVALID.code());
    }

    @Test
    void validatesKeyLengthByDeclaredAlgorithm() {
        CryptoKeyRing keyRing = new CryptoKeyRing(properties(Map.of(
                "dictionary", definition("AES_256_GCM", "dict-v1", false, Map.of("dict-v1", KEY_V1)))), registry);
        assertThat(keyRing.activeKey("dictionary").material()).hasSize(32);

        CryptoKeyRing shortKeyRing = new CryptoKeyRing(properties(Map.of(
                "dictionary", definition("AES_256_GCM", "dict-v1", false,
                        Map.of("dict-v1", Base64.getEncoder().encodeToString(new byte[16]))))), registry);
        assertThatThrownBy(() -> shortKeyRing.activeKey("dictionary"))
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(CryptoErrors.KEY_INVALID.code());
    }

    @Test
    void resolvesActiveAndHistoricalVersionsWithoutFallback() {
        Map<String, String> materials = new LinkedHashMap<>();
        materials.put("dict-v1", KEY_V1);
        materials.put("dict-v2", KEY_V2);
        CryptoKeyRing keyRing = new CryptoKeyRing(properties(Map.of(
                "dictionary", definition("AES_256_GCM", "dict-v2", false, materials))), registry);

        assertThat(keyRing.activeKey("dictionary").keyId()).isEqualTo("dict-v2");
        assertThat(keyRing.decryptKey("dictionary", "dict-v1", "AES_256_GCM").keyId()).isEqualTo("dict-v1");
        assertThatThrownBy(() -> keyRing.decryptKey("dictionary", "removed-v1", "AES_256_GCM"))
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(CryptoErrors.KEY_UNAVAILABLE.code());
        assertThatThrownBy(() -> keyRing.decryptKey("dictionary", "dict-v2", "OTHER_ALG"))
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(CryptoErrors.ALGORITHM_UNSUPPORTED.code());
        assertThatThrownBy(() -> keyRing.decryptKey("missing", "dict-v2", "AES_256_GCM"))
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(CryptoErrors.KEY_UNAVAILABLE.code());
    }

    @Test
    void rejectsInvalidConfigurationShape() {
        assertConfigInvalid(properties(Map.of("bad key!", definition("AES_256_GCM", "v1", false, Map.of("v1", KEY_V1)))));
        assertConfigInvalid(properties(Map.of("dictionary",
                definition("AES_256_GCM", "bad:version", false, Map.of("v1", KEY_V1)))));
        assertConfigInvalid(properties(Map.of("dictionary",
                definition("AES_256_GCM", "v1", false, Map.of("bad:version", KEY_V1)))));
        assertConfigInvalid(properties(Map.of("dictionary",
                definition("AES 256", "v1", false, Map.of("v1", KEY_V1)))));
    }

    private CryptoKeyProperties properties(Map<String, CryptoKeyProperties.KeyDefinition> definitions) {
        CryptoKeyProperties properties = new CryptoKeyProperties();
        properties.setKeys(new LinkedHashMap<>(definitions));
        return properties;
    }

    private CryptoKeyProperties.KeyDefinition definition(String algorithm, String activeKeyId, boolean required,
                                                          Map<String, String> materials) {
        CryptoKeyProperties.KeyDefinition definition = new CryptoKeyProperties.KeyDefinition();
        definition.setAlgorithm(algorithm);
        definition.setActiveKeyId(activeKeyId);
        definition.setRequired(required);
        definition.setMaterials(new LinkedHashMap<>(materials));
        return definition;
    }

    private void assertStartupFailure(CryptoKeyProperties properties, String expectedCode) {
        assertThatThrownBy(() -> new CryptoKeyRing(properties, registry))
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(expectedCode);
    }

    private void assertConfigInvalid(CryptoKeyProperties properties) {
        assertStartupFailure(properties, CryptoErrors.CONFIG_INVALID.code());
    }

    private static String key(String raw) {
        return Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }
}
