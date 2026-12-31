package com.cu.identityhub.host.crypto.internal.signature;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import com.cu.identityhub.host.crypto.internal.signature.algorithm.SignatureAlgorithmProvider;
import com.cu.identityhub.host.crypto.internal.signature.algorithm.SignatureAlgorithmRegistry;
import com.cu.identityhub.host.crypto.internal.signature.algorithm.SignatureKeyMaterial;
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
 * 验证签名密钥环的配置校验、required 启动校验、纯验签公钥、版本轮转、延迟失败与算法注册表边界。
 *
 * @author kewen
 * @since 2026-12-31
 */
class SignatureKeyRingTest {

    private static final String KEY_V1_PRIV = base64("S001");
    private static final String KEY_V1_PUB = base64("P001");
    private static final String KEY_V2_PRIV = base64("S002");
    private static final String KEY_V2_PUB = base64("P002");
    private final SignatureAlgorithmRegistry registry =
            new SignatureAlgorithmRegistry(List.of(new FakeProvider()));

    @Test
    void optionalKeyCanBeMissingUntilUsed() {
        SignatureKeyRing keyRing = new SignatureKeyRing(properties(Map.of(
                "audit-sign", definition("TEST_SIGN", "v1", false, Map.of()))), registry);

        assertFailure(() -> keyRing.signingKey("audit-sign"), CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> keyRing.verifyKey("audit-sign", "v1", "TEST_SIGN"),
                CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> keyRing.signingKey("missing"), CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> keyRing.signingKey(null), CryptoErrors.KEY_UNAVAILABLE.code());
    }

    @Test
    void reportsConfiguredLogicalKeysIncludingOptionalMissingMaterial() {
        SignatureKeyRing keyRing = new SignatureKeyRing(properties(Map.of(
                "audit-sign", definition("TEST_SIGN", "v1", false, Map.of()))), registry);

        assertThat(keyRing.hasKey("audit-sign")).isTrue();
        assertThat(keyRing.hasKey("missing")).isFalse();
        assertThat(keyRing.hasKey(null)).isFalse();
    }

    @Test
    void requiredKeyIsValidatedAtStartup() {
        assertStartupFailure(properties(Map.of(
                "audit-sign", definition("TEST_SIGN", "v1", true, Map.of()))),
                CryptoErrors.KEY_UNAVAILABLE.code());
        assertStartupFailure(properties(Map.of(
                "audit-sign", definition("TEST_SIGN", "v1", true,
                        Map.of("v1", material("", ""))))), CryptoErrors.KEY_INVALID.code());
        assertStartupFailure(properties(Map.of(
                "audit-sign", definition("TEST_SIGN", "v1", true,
                        Map.of("v1", material(KEY_V1_PRIV, "not-base64!"))))),
                CryptoErrors.KEY_INVALID.code());
        assertStartupFailure(properties(Map.of(
                "audit-sign", definition("TEST_SIGN", "v1", true,
                        Map.of("v1", material(KEY_V1_PRIV, base64("X001")))))),
                CryptoErrors.KEY_INVALID.code());
        assertStartupFailure(properties(Map.of(
                "audit-sign", definition("TEST_SIGN", "v1", true,
                        Map.of("v1", material(KEY_V1_PRIV, KEY_V2_PUB))))),
                CryptoErrors.KEY_INVALID.code());
        assertStartupFailure(properties(Map.of(
                "audit-sign", definition("TEST_SIGN", "v1", true,
                        Map.of("v1", material(null, KEY_V1_PUB))))),
                CryptoErrors.KEY_UNAVAILABLE.code());
        assertStartupFailure(properties(Map.of(
                "audit-sign", definition("UNKNOWN_ALG", "v1", true,
                        Map.of("v1", material(KEY_V1_PRIV, KEY_V1_PUB))))),
                CryptoErrors.ALGORITHM_UNSUPPORTED.code());
    }

    @Test
    void optionalKeyInvalidMaterialFailsLazily() {
        SignatureKeyRing invalidBase64 = new SignatureKeyRing(properties(Map.of(
                "audit-sign", definition("TEST_SIGN", "v1", false,
                        Map.of("v1", material(KEY_V1_PRIV, "not-base64!"))))), registry);
        assertFailure(() -> invalidBase64.signingKey("audit-sign"), CryptoErrors.KEY_INVALID.code());

        SignatureKeyRing mismatched = new SignatureKeyRing(properties(Map.of(
                "audit-sign", definition("TEST_SIGN", "v1", false,
                        Map.of("v1", material(KEY_V1_PRIV, KEY_V2_PUB))))), registry);
        assertFailure(() -> mismatched.signingKey("audit-sign"), CryptoErrors.KEY_INVALID.code());

        SignatureKeyRing missingPublic = new SignatureKeyRing(properties(Map.of(
                "audit-sign", definition("TEST_SIGN", "v1", false,
                        Map.of("v1", material(KEY_V1_PRIV, ""))))), registry);
        assertFailure(() -> missingPublic.signingKey("audit-sign"), CryptoErrors.KEY_INVALID.code());
    }

    @Test
    void supportsPublicOnlyVerificationKeyWithoutActiveAndRejectsSigning() {
        SignatureKeyRing keyRing = new SignatureKeyRing(properties(Map.of(
                "audit-sign", definition("TEST_SIGN", null, true,
                        Map.of("v1", material(null, KEY_V1_PUB))))), registry);

        SignatureKeyRing.ResolvedKey resolved = keyRing.verifyKey("audit-sign", "v1", "TEST_SIGN");
        assertThat(resolved.keyName()).isEqualTo("audit-sign");
        assertThat(resolved.keyId()).isEqualTo("v1");
        assertThat(resolved.algorithm()).isEqualTo("TEST_SIGN");
        assertThat(resolved.material().hasPrivateKey()).isFalse();
        assertFailure(() -> keyRing.signingKey("audit-sign"), CryptoErrors.KEY_UNAVAILABLE.code());
    }

    @Test
    void resolvesActiveAndHistoricalVersionsWithoutFallback() {
        Map<String, SignatureKeyProperties.KeyMaterial> materials = new LinkedHashMap<>();
        materials.put("v1", material(KEY_V1_PRIV, KEY_V1_PUB));
        materials.put("v2", material(KEY_V2_PRIV, KEY_V2_PUB));
        SignatureKeyRing keyRing = new SignatureKeyRing(properties(Map.of(
                "audit-sign", definition("TEST_SIGN", "v2", false, materials))), registry);

        SignatureKeyRing.ResolvedKey active = keyRing.signingKey("audit-sign");
        assertThat(active.keyName()).isEqualTo("audit-sign");
        assertThat(active.keyId()).isEqualTo("v2");
        assertThat(active.algorithm()).isEqualTo("TEST_SIGN");
        assertThat(active.material().hasPrivateKey()).isTrue();

        SignatureKeyRing.ResolvedKey historical =
                keyRing.verifyKey("audit-sign", "v1", "TEST_SIGN");
        assertThat(historical.keyId()).isEqualTo("v1");
        assertThat(historical.material().hasPrivateKey()).isTrue();
        assertThat(keyRing.verifyKey("audit-sign", "v2", "TEST_SIGN").material())
                .isSameAs(active.material());

        assertFailure(() -> keyRing.verifyKey("audit-sign", "removed-v1", "TEST_SIGN"),
                CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> keyRing.verifyKey("audit-sign", "v2", "OTHER_ALG"),
                CryptoErrors.ALGORITHM_UNSUPPORTED.code());
        assertFailure(() -> keyRing.verifyKey("missing", "v2", "TEST_SIGN"),
                CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> keyRing.verifyKey(null, "v2", "TEST_SIGN"),
                CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> keyRing.verifyKey("audit-sign", null, "TEST_SIGN"),
                CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> keyRing.verifyKey("audit-sign", "v2", null),
                CryptoErrors.KEY_UNAVAILABLE.code());
    }

    @Test
    void rejectsInvalidConfigurationShape() {
        assertStartupFailure(properties(Map.of(
                "bad key!",
                definition("TEST_SIGN", "v1", false,
                        Map.of("v1", material(KEY_V1_PRIV, KEY_V1_PUB))))),
                CryptoErrors.CONFIG_INVALID.code());
        assertStartupFailure(properties(Map.of(
                "audit-sign",
                definition("TEST_SIGN", "bad:version", false,
                        Map.of("v1", material(KEY_V1_PRIV, KEY_V1_PUB))))),
                CryptoErrors.CONFIG_INVALID.code());
        assertStartupFailure(properties(Map.of(
                "audit-sign",
                definition("TEST_SIGN", "v1", false,
                        Map.of("bad:version", material(KEY_V1_PRIV, KEY_V1_PUB))))),
                CryptoErrors.CONFIG_INVALID.code());
        assertStartupFailure(properties(Map.of(
                "audit-sign",
                definition("TEST SIGN", "v1", false,
                        Map.of("v1", material(KEY_V1_PRIV, KEY_V1_PUB))))),
                CryptoErrors.CONFIG_INVALID.code());
        assertStartupFailure(properties(Map.of(
                "audit-sign",
                definition("TEST_SIGN", " ", false,
                        Map.of("v1", material(KEY_V1_PRIV, KEY_V1_PUB))))),
                CryptoErrors.CONFIG_INVALID.code());
    }

    @Test
    void registryRejectsEmptyDuplicateAndInvalidProviders() {
        assertFailure(() -> new SignatureAlgorithmRegistry(List.of()), CryptoErrors.CONFIG_INVALID.code());
        assertFailure(() -> new SignatureAlgorithmRegistry(List.of(new FakeProvider(), new FakeProvider())),
                CryptoErrors.CONFIG_INVALID.code());
        assertFailure(() -> new SignatureAlgorithmRegistry(List.of(new FakeProvider("bad id"))),
                CryptoErrors.CONFIG_INVALID.code());
        SignatureAlgorithmRegistry valid = new SignatureAlgorithmRegistry(List.of(new FakeProvider()));
        assertFailure(() -> valid.require("UNKNOWN"), CryptoErrors.ALGORITHM_UNSUPPORTED.code());
        assertFailure(() -> valid.require(null), CryptoErrors.ALGORITHM_UNSUPPORTED.code());
    }

    private SignatureKeyProperties properties(Map<String, SignatureKeyProperties.KeyDefinition> definitions) {
        SignatureKeyProperties properties = new SignatureKeyProperties();
        properties.setKeys(new LinkedHashMap<>(definitions));
        return properties;
    }

    private SignatureKeyProperties.KeyDefinition definition(
            String algorithm, String activeKeyId, boolean required,
            Map<String, SignatureKeyProperties.KeyMaterial> materials) {
        SignatureKeyProperties.KeyDefinition definition = new SignatureKeyProperties.KeyDefinition();
        definition.setAlgorithm(algorithm);
        definition.setActiveKeyId(activeKeyId);
        definition.setRequired(required);
        definition.setMaterials(new LinkedHashMap<>(materials));
        return definition;
    }

    private SignatureKeyProperties.KeyMaterial material(String privateKey, String publicKey) {
        SignatureKeyProperties.KeyMaterial material = new SignatureKeyProperties.KeyMaterial();
        material.setPrivateKey(privateKey);
        material.setPublicKey(publicKey);
        return material;
    }

    private void assertStartupFailure(SignatureKeyProperties properties, String expectedCode) {
        assertFailure(() -> new SignatureKeyRing(properties, registry), expectedCode);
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
     * 测试用签名算法提供者：仅校验四字节、以 P 开头的公钥与以 S 开头且末位匹配的私钥。
     *
     * @author kewen
     * @since 2026-12-31
     */
    private static final class FakeProvider implements SignatureAlgorithmProvider {

        private final String algorithmId;

        private FakeProvider() {
            this("TEST_SIGN");
        }

        private FakeProvider(String algorithmId) {
            this.algorithmId = algorithmId;
        }

        @Override
        public String algorithmId() {
            return algorithmId;
        }

        @Override
        public SignatureKeyMaterial parseKeyMaterial(byte[] privateKeyDer, byte[] publicKeyDer) {
            if (publicKeyDer == null || publicKeyDer.length != 4 || publicKeyDer[0] != 'P') {
                throw new CryptoException(CryptoErrors.KEY_INVALID, "public key is invalid");
            }
            if (privateKeyDer != null && (privateKeyDer.length != 4
                    || privateKeyDer[0] != 'S' || privateKeyDer[3] != publicKeyDer[3])) {
                throw new CryptoException(CryptoErrors.KEY_INVALID, "key pair does not match");
            }
            return new FakeKeyMaterial(privateKeyDer);
        }

        @Override
        public byte[] sign(SignatureKeyMaterial keyMaterial, byte[] signedBytes) {
            if (!(keyMaterial instanceof FakeKeyMaterial material) || !material.hasPrivateKey()) {
                throw new CryptoException(CryptoErrors.KEY_UNAVAILABLE, "signing private key is unavailable");
            }
            return Arrays.copyOf(signedBytes, signedBytes.length);
        }

        @Override
        public void verify(SignatureKeyMaterial keyMaterial, byte[] signedBytes, byte[] signature) {
            if (!(keyMaterial instanceof FakeKeyMaterial)
                    || signature == null || !Arrays.equals(signedBytes, signature)) {
                throw new CryptoException(CryptoErrors.SIGNATURE_INVALID, "signature verification failed");
            }
        }
    }

    /**
     * 测试用签名密钥材料载体。
     *
     * @param privateKey PKCS#8 私钥字节；纯验签时为 null
     * @author kewen
     * @since 2026-12-31
     */
    private record FakeKeyMaterial(byte[] privateKey) implements SignatureKeyMaterial {

        @Override
        public boolean hasPrivateKey() {
            return privateKey != null;
        }
    }
}
