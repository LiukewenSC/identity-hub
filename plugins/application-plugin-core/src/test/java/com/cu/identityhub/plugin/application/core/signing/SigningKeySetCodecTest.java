package com.cu.identityhub.plugin.application.core.signing;

import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证签名密钥集 JSON 的往返、版本、唯一 ACTIVE、材料约束和容量校验。
 *
 * @author kewen
 * @since 2026-12-10
 */
class SigningKeySetCodecTest {

    private final SigningKeySetCodec codec = new SigningKeySetCodec(new ObjectMapper());

    @Test
    void serializesAndParsesKeySet() {
        SigningKeySet keySet = new SigningKeySet(SigningKeySet.CURRENT_VERSION, List.of(
                entry("active", SigningKeyStatus.ACTIVE, material("active")),
                entry("next", SigningKeyStatus.NEXT, material("next")),
                new SigningKeyEntry("old", SigningKeyStatus.RETIRED, "2026-12-01T00:00:00Z",
                        "2026-12-01T00:00:00Z", "2026-12-09T00:00:00Z", null, null, null,
                        material("old"))));

        String json = codec.serialize(keySet);
        SigningKeySet parsed = codec.parse(json);

        assertThat(parsed.keys()).hasSize(3);
        assertThat(parsed.activeKey().orElseThrow().keyId()).isEqualTo("active");
        assertThat(parsed.publishedKeys()).extracting(SigningKeyEntry::keyId)
                .containsExactly("active", "next", "old");
    }

    @Test
    void rejectsUnsupportedVersion() {
        assertThatThrownBy(() -> codec.parse("""
                {"version":2,"keys":[]}
                """))
                .isInstanceOf(SigningKeyException.class)
                .hasMessageContaining("unsupported");
    }

    @Test
    void rejectsTwoActiveKeys() {
        SigningKeySet keySet = new SigningKeySet(SigningKeySet.CURRENT_VERSION, List.of(
                entry("a", SigningKeyStatus.ACTIVE, material("a")),
                entry("b", SigningKeyStatus.ACTIVE, material("b"))));

        assertThatThrownBy(() -> codec.parse(codec.serialize(keySet)))
                .isInstanceOf(SigningKeyException.class)
                .hasMessageContaining("exactly one ACTIVE");
    }

    @Test
    void rejectsDestroyedKeyWithPrivateMaterial() {
        SigningKeySet keySet = new SigningKeySet(SigningKeySet.CURRENT_VERSION, List.of(
                entry("active", SigningKeyStatus.ACTIVE, material("active")),
                entry("destroyed", SigningKeyStatus.DESTROYED, material("destroyed"))));

        assertThatThrownBy(() -> codec.parse(codec.serialize(keySet)))
                .isInstanceOf(SigningKeyException.class)
                .hasMessageContaining("must not contain private material");
    }

    @Test
    void rejectsTooManyKeys() {
        SigningKeySet keySet = new SigningKeySet(SigningKeySet.CURRENT_VERSION, java.util.stream.IntStream
                .range(0, SigningKeySet.MAX_KEYS + 1)
                .mapToObj(index -> entry("key-" + index, index == 0
                        ? SigningKeyStatus.ACTIVE : SigningKeyStatus.DISABLED, material("key-" + index)))
                .toList());

        assertThatThrownBy(() -> codec.parse(codec.serialize(keySet)))
                .isInstanceOf(SigningKeyException.class)
                .hasMessageContaining("maximum key count");
    }

    @Test
    void detectsEnvelopeAndLegacyFormats() {
        assertThat(codec.isEnvelope("{\"version\":1,\"keys\":[]}")).isTrue();
        assertThat(codec.isEnvelope("{\"keys\":[]}")).isTrue();
        assertThat(codec.isEnvelope("{\"kty\":\"RSA\"}")).isFalse();
        assertThat(codec.isEnvelope("{\"privateKey\":\"x\",\"certificate\":\"y\"}")).isFalse();
        assertThat(codec.isEnvelope("not-json")).isTrue();
    }

    @Test
    void descriptorExposesPublicMaterialOnly() {
        SigningKeyPluginDescriptor plugin = new SigningKeyPluginDescriptor(
                "oidc", "global", "OIDC id_token 签名", "RS256", "/application/oidc/jwks");
        SigningKeyDescriptor descriptor = SigningKeyDescriptor.from(plugin,
                entry("active", SigningKeyStatus.ACTIVE, material("active")));

        assertThat(descriptor.publicMaterial()).isEqualTo("public-active");
        assertThat(descriptor.publicMaterialFormat()).isEqualTo("JWK");
        assertThat(descriptor.toString()).doesNotContain("private-active");
    }

    private SigningKeyEntry entry(String keyId, SigningKeyStatus status, SigningKeyMaterial material) {
        String activatedAt = status == SigningKeyStatus.ACTIVE ? "2026-12-01T00:00:00Z" : null;
        return new SigningKeyEntry(keyId, status, "2026-12-01T00:00:00Z", activatedAt,
                null, null, null, null, material);
    }

    private SigningKeyMaterial material(String keyId) {
        return new SigningKeyMaterial("private-" + keyId, "public-" + keyId, "JWK");
    }
}
