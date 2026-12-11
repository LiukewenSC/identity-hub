package com.cu.identityhub.plugin.application.core.signing;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证签名密钥集状态机的轮转、激活、停用、销毁、紧急轮转和容量约束。
 *
 * @author kewen
 * @since 2026-12-10
 */
class SigningKeySetTransitionsTest {

    private static final Instant NOW = Instant.parse("2026-12-10T00:00:00Z");

    @Test
    void rotateAddsNextKeyAndRejectsSecondNext() {
        SigningKeySet current = activeSet();
        SigningKeyEntry next = entry("next", SigningKeyStatus.NEXT);

        SigningKeySet rotated = SigningKeySetTransitions.rotate(current, next);

        assertThat(rotated.findKey("next")).isPresent();
        assertThat(rotated.activeKey()).contains(current.activeKey().orElseThrow());
        assertThatThrownBy(() -> SigningKeySetTransitions.rotate(rotated, entry("next-2", SigningKeyStatus.NEXT)))
                .isInstanceOf(SigningKeyException.class)
                .hasMessageContaining("NEXT signing key already exists");
    }

    @Test
    void activatePromotesNextAndRetiresActive() {
        SigningKeySet rotated = SigningKeySetTransitions.rotate(activeSet(), entry("next", SigningKeyStatus.NEXT));

        SigningKeySetTransitions.ActivateResult result =
                SigningKeySetTransitions.activate(rotated, "next", NOW);

        assertThat(result.activated().status()).isEqualTo(SigningKeyStatus.ACTIVE);
        assertThat(result.retired().status()).isEqualTo(SigningKeyStatus.RETIRED);
        assertThat(result.retired().retiredAt()).isEqualTo(NOW.toString());
        assertThat(result.keySet().activeKey().orElseThrow().keyId()).isEqualTo("next");
        assertThat(result.keySet().nextKey()).isEmpty();
    }

    @Test
    void disableRejectsActiveAndDisablesRetired() {
        SigningKeySet activated = SigningKeySetTransitions
                .activate(SigningKeySetTransitions.rotate(activeSet(), entry("next", SigningKeyStatus.NEXT)),
                        "next", NOW)
                .keySet();

        assertThatThrownBy(() -> SigningKeySetTransitions.disable(activated, "next", NOW, "MANUAL"))
                .isInstanceOf(SigningKeyException.class)
                .hasMessageContaining("ACTIVE signing key cannot be disabled directly");

        SigningKeySet disabled = SigningKeySetTransitions.disable(activated, "old", NOW, "ROTATED");
        assertThat(disabled.findKey("old").orElseThrow().status()).isEqualTo(SigningKeyStatus.DISABLED);
        assertThat(disabled.findKey("old").orElseThrow().reason()).isEqualTo("ROTATED");
    }

    @Test
    void destroyOnlyDisabledAndRemovesPrivateMaterial() {
        SigningKeySet retired = SigningKeySetTransitions
                .activate(SigningKeySetTransitions.rotate(activeSet(), entry("next", SigningKeyStatus.NEXT)),
                        "next", NOW)
                .keySet();
        SigningKeySet disabled = SigningKeySetTransitions.disable(retired, "old", NOW, "ROTATED");

        assertThatThrownBy(() -> SigningKeySetTransitions.destroy(disabled, "next", NOW))
                .isInstanceOf(SigningKeyException.class)
                .hasMessageContaining("only a DISABLED signing key can be destroyed");

        SigningKeySet destroyed = SigningKeySetTransitions.destroy(disabled, "old", NOW);
        SigningKeyEntry key = destroyed.findKey("old").orElseThrow();
        assertThat(key.status()).isEqualTo(SigningKeyStatus.DESTROYED);
        assertThat(key.hasPrivateMaterial()).isFalse();
        assertThat(key.material().publicMaterial()).isEqualTo("public-old");
    }

    @Test
    void emergencyRotateUsesExistingNext() {
        SigningKeySet rotated = SigningKeySetTransitions.rotate(activeSet(), entry("next", SigningKeyStatus.NEXT));

        SigningKeySetTransitions.EmergencyRotateResult result =
                SigningKeySetTransitions.emergencyRotate(rotated, rotated.nextKey().orElseThrow(), NOW, "COMPROMISED");

        assertThat(result.activated().keyId()).isEqualTo("next");
        assertThat(result.disabled().keyId()).isEqualTo("old");
        assertThat(result.disabled().status()).isEqualTo(SigningKeyStatus.DISABLED);
        assertThat(result.disabled().reason()).isEqualTo("COMPROMISED");
        assertThat(result.keySet().activeKey().orElseThrow().keyId()).isEqualTo("next");
        assertThat(result.keySet().nextKey()).isEmpty();
    }

    @Test
    void emergencyRotateCreatesNewActiveWhenNoNext() {
        SigningKeyEntry candidate = entry("emergency", SigningKeyStatus.NEXT);

        SigningKeySetTransitions.EmergencyRotateResult result =
                SigningKeySetTransitions.emergencyRotate(activeSet(), candidate, NOW, "PRIVATE_KEY_LEAK");

        assertThat(result.keySet().activeKey().orElseThrow().keyId()).isEqualTo("emergency");
        assertThat(result.keySet().findKey("old").orElseThrow().status()).isEqualTo(SigningKeyStatus.DISABLED);
        assertThat(result.keySet().findKey("emergency").orElseThrow().status()).isEqualTo(SigningKeyStatus.ACTIVE);
    }

    @Test
    void prunesOldestDestroyedWhenAtCapacity() {
        List<SigningKeyEntry> keys = new ArrayList<>();
        keys.add(entry("active", SigningKeyStatus.ACTIVE));
        for (int i = 0; i < SigningKeySet.MAX_KEYS - 1; i++) {
            keys.add(new SigningKeyEntry("destroyed-" + i, SigningKeyStatus.DESTROYED,
                    "2026-12-0" + (i + 1) + "T00:00:00Z", null, null, null, null, null,
                    material().withoutPrivateMaterial()));
        }
        SigningKeySet current = new SigningKeySet(SigningKeySet.CURRENT_VERSION, keys);

        SigningKeySet rotated = SigningKeySetTransitions.rotate(current, entry("next", SigningKeyStatus.NEXT));

        assertThat(rotated.keys()).hasSize(SigningKeySet.MAX_KEYS);
        assertThat(rotated.findKey("destroyed-0")).isEmpty();
        assertThat(rotated.findKey("next")).isPresent();
    }

    private SigningKeySet activeSet() {
        return new SigningKeySet(SigningKeySet.CURRENT_VERSION,
                List.of(entry("old", SigningKeyStatus.ACTIVE)));
    }

    private SigningKeyEntry entry(String keyId, SigningKeyStatus status) {
        String activatedAt = status == SigningKeyStatus.ACTIVE ? "2026-12-01T00:00:00Z" : null;
        return new SigningKeyEntry(keyId, status, "2026-12-01T00:00:00Z", activatedAt,
                null, null, null, null, material(keyId));
    }

    private SigningKeyMaterial material() {
        return new SigningKeyMaterial("private", "public", "JWK");
    }

    private SigningKeyMaterial material(String keyId) {
        return new SigningKeyMaterial("private-" + keyId, "public-" + keyId, "JWK");
    }
}
