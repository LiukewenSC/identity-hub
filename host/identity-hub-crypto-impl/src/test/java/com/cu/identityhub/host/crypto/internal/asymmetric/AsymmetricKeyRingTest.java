package com.cu.identityhub.host.crypto.internal.asymmetric;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmProvider;
import com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmRegistry;
import com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.AsymmetricKeyPair;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证非对称密钥环的配置校验、required 启动校验、版本轮转、缺失材料与算法注册表边界。
 *
 * @author kewen
 * @since 2026-12-31
 */
class AsymmetricKeyRingTest {

    private static final String KEY_V1 = base64("KEY1");
    private static final String KEY_V2 = base64("KEY2");
    private final AsymmetricAlgorithmRegistry registry =
            new AsymmetricAlgorithmRegistry(List.of(new FakeProvider()));

    @Test
    void optionalKeyCanBeMissingUntilUsed() {
        AsymmetricKeyRing keyRing = new AsymmetricKeyRing(properties(Map.of(
                "audit-detail", definition("TEST_ASYM", "v1", false, Map.of()))), registry);

        assertFailure(() -> keyRing.activeKey("audit-detail"), CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> keyRing.activeKey("missing"), CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> keyRing.activeKey(null), CryptoErrors.KEY_UNAVAILABLE.code());
    }

    @Test
    void reportsConfiguredLogicalKeysIncludingOptionalMissingMaterial() {
        AsymmetricKeyRing keyRing = new AsymmetricKeyRing(properties(Map.of(
                "audit-detail", definition("TEST_ASYM", "v1", false, Map.of()))), registry);

        assertThat(keyRing.hasKey("audit-detail")).isTrue();
        assertThat(keyRing.hasKey("missing")).isFalse();
        assertThat(keyRing.hasKey(null)).isFalse();
    }

    @Test
    void requiredKeyIsValidatedAtStartup() {
        assertStartupFailure(properties(Map.of(
                "audit-detail", definition("TEST_ASYM", "v1", true,
                        Map.of("v1", material("", ""))))), CryptoErrors.KEY_UNAVAILABLE.code());
        assertStartupFailure(properties(Map.of(
                "audit-detail", definition("TEST_ASYM", "v1", true,
                        Map.of("v1", material("not-base64!", KEY_V1))))), CryptoErrors.KEY_INVALID.code());
        assertStartupFailure(properties(Map.of(
                "audit-detail", definition("TEST_ASYM", "v1", true,
                        Map.of("v1", material(base64("BAD"), KEY_V1))))), CryptoErrors.KEY_INVALID.code());
        assertStartupFailure(properties(Map.of(
                "audit-detail", definition("TEST_ASYM", "v1", true,
                        Map.of("v1", material(KEY_V1, KEY_V2))))), CryptoErrors.KEY_INVALID.code());
        assertStartupFailure(properties(Map.of(
                "audit-detail", definition("TEST_ASYM", "v1", true,
                        Map.of("v1", material(KEY_V1, ""))))), CryptoErrors.KEY_INVALID.code());
        assertStartupFailure(properties(Map.of(
                "audit-detail", definition("UNKNOWN_ALG", "v1", true,
                        Map.of("v1", material(KEY_V1, KEY_V1))))), CryptoErrors.ALGORITHM_UNSUPPORTED.code());
    }

    @Test
    void optionalKeyInvalidMaterialFailsLazily() {
        AsymmetricKeyRing invalidBase64 = new AsymmetricKeyRing(properties(Map.of(
                "audit-detail", definition("TEST_ASYM", "v1", false,
                        Map.of("v1", material("not-base64!", KEY_V1))))), registry);
        assertFailure(() -> invalidBase64.activeKey("audit-detail"), CryptoErrors.KEY_INVALID.code());

        AsymmetricKeyRing incomplete = new AsymmetricKeyRing(properties(Map.of(
                "audit-detail", definition("TEST_ASYM", "v1", false,
                        Map.of("v1", material(KEY_V1, ""))))), registry);
        assertFailure(() -> incomplete.activeKey("audit-detail"), CryptoErrors.KEY_INVALID.code());
    }

    @Test
    void resolvesActiveAndHistoricalVersionsWithoutFallback() {
        Map<String, AsymmetricKeyProperties.KeyMaterial> materials = new LinkedHashMap<>();
        materials.put("v1", material(KEY_V1, KEY_V1));
        materials.put("v2", material(KEY_V2, KEY_V2));
        AsymmetricKeyRing keyRing = new AsymmetricKeyRing(properties(Map.of(
                "audit-detail", definition("TEST_ASYM", "v2", false, materials))), registry);

        AsymmetricKeyRing.ResolvedKey active = keyRing.activeKey("audit-detail");
        assertThat(active.keyName()).isEqualTo("audit-detail");
        assertThat(active.keyId()).isEqualTo("v2");
        assertThat(active.algorithm()).isEqualTo("TEST_ASYM");
        assertThat(active.keyPair()).isNotNull();

        AsymmetricKeyRing.ResolvedKey historical =
                keyRing.decryptKey("audit-detail", "v1", "TEST_ASYM");
        assertThat(historical.keyId()).isEqualTo("v1");

        assertFailure(() -> keyRing.decryptKey("audit-detail", "removed-v1", "TEST_ASYM"),
                CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> keyRing.decryptKey("audit-detail", "v2", "OTHER_ALG"),
                CryptoErrors.ALGORITHM_UNSUPPORTED.code());
        assertFailure(() -> keyRing.decryptKey("missing", "v2", "TEST_ASYM"),
                CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> keyRing.decryptKey(null, "v2", "TEST_ASYM"),
                CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> keyRing.decryptKey("audit-detail", null, "TEST_ASYM"),
                CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> keyRing.decryptKey("audit-detail", "v2", null),
                CryptoErrors.KEY_UNAVAILABLE.code());
    }

    @Test
    void rejectsInvalidConfigurationShape() {
        assertStartupFailure(properties(Map.of(
                "bad key!",
                definition("TEST_ASYM", "v1", false, Map.of("v1", material(KEY_V1, KEY_V1))))),
                CryptoErrors.CONFIG_INVALID.code());
        assertStartupFailure(properties(Map.of(
                "audit-detail",
                definition("TEST_ASYM", "bad:version", false, Map.of("v1", material(KEY_V1, KEY_V1))))),
                CryptoErrors.CONFIG_INVALID.code());
        assertStartupFailure(properties(Map.of(
                "audit-detail",
                definition("TEST_ASYM", "v1", false, Map.of("bad:version", material(KEY_V1, KEY_V1))))),
                CryptoErrors.CONFIG_INVALID.code());
        assertStartupFailure(properties(Map.of(
                "audit-detail",
                definition("TEST ASYM", "v1", false, Map.of("v1", material(KEY_V1, KEY_V1))))),
                CryptoErrors.CONFIG_INVALID.code());
    }

    @Test
    void registryRejectsEmptyDuplicateAndInvalidProviders() {
        assertFailure(() -> new AsymmetricAlgorithmRegistry(List.of()), CryptoErrors.CONFIG_INVALID.code());
        assertFailure(() -> new AsymmetricAlgorithmRegistry(List.of(new FakeProvider(), new FakeProvider())),
                CryptoErrors.CONFIG_INVALID.code());
        assertFailure(() -> new AsymmetricAlgorithmRegistry(List.of(new FakeProvider("bad id"))),
                CryptoErrors.CONFIG_INVALID.code());
        AsymmetricAlgorithmRegistry valid = new AsymmetricAlgorithmRegistry(List.of(new FakeProvider()));
        assertFailure(() -> valid.require("UNKNOWN"), CryptoErrors.ALGORITHM_UNSUPPORTED.code());
        assertFailure(() -> valid.require(null), CryptoErrors.ALGORITHM_UNSUPPORTED.code());
    }

    private AsymmetricKeyProperties properties(Map<String, AsymmetricKeyProperties.KeyDefinition> definitions) {
        AsymmetricKeyProperties properties = new AsymmetricKeyProperties();
        properties.setKeys(new LinkedHashMap<>(definitions));
        return properties;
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

    private AsymmetricKeyProperties.KeyMaterial material(String privateKey, String publicKey) {
        AsymmetricKeyProperties.KeyMaterial material = new AsymmetricKeyProperties.KeyMaterial();
        material.setPrivateKey(privateKey);
        material.setPublicKey(publicKey);
        return material;
    }

    private void assertStartupFailure(AsymmetricKeyProperties properties, String expectedCode) {
        assertFailure(() -> new AsymmetricKeyRing(properties, registry), expectedCode);
    }

    private void assertFailure(Runnable action, String expectedCode) {
        assertThatThrownBy(action::run)
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(expectedCode);
    }

    private static String base64(String raw) {
        return Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 测试用非对称算法提供者：仅校验四字节且以 K 开头、公私钥相同的伪密钥材料。
     *
     * @author kewen
     * @since 2026-12-31
     */
    private static final class FakeProvider implements AsymmetricAlgorithmProvider {

        private final String algorithmId;

        private FakeProvider() {
            this("TEST_ASYM");
        }

        private FakeProvider(String algorithmId) {
            this.algorithmId = algorithmId;
        }

        @Override
        public String algorithmId() {
            return algorithmId;
        }

        @Override
        public AsymmetricKeyPair parseKeyPair(byte[] privateKeyDer, byte[] publicKeyDer) {
            if (privateKeyDer == null || publicKeyDer == null
                    || privateKeyDer.length != 4 || publicKeyDer.length != 4
                    || privateKeyDer[0] != 'K' || publicKeyDer[0] != 'K') {
                throw new CryptoException(CryptoErrors.KEY_INVALID, "key material is invalid");
            }
            if (!Arrays.equals(privateKeyDer, publicKeyDer)) {
                throw new CryptoException(CryptoErrors.KEY_INVALID, "key pair does not match");
            }
            return new FakeKeyPair();
        }

        @Override
        public byte[] encrypt(AsymmetricKeyPair keyPair, byte[] plaintext, byte[] headerBytes) {
            return plaintext;
        }

        @Override
        public byte[] decrypt(AsymmetricKeyPair keyPair, byte[] ciphertext, byte[] headerBytes) {
            return ciphertext;
        }
    }

    /**
     * 测试用非对称密钥对载体。
     *
     * @author kewen
     * @since 2026-12-31
     */
    private static final class FakeKeyPair implements AsymmetricKeyPair {
    }
}
