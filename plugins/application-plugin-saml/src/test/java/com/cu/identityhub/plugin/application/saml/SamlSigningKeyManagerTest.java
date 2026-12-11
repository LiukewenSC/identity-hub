package com.cu.identityhub.plugin.application.saml;

import com.cu.identityhub.plugin.application.core.host.ApplicationPluginStateService;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyDescriptor;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyException;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyStatus;
import java.util.Base64;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 SAML IdP 签名密钥首次生成、持久化、跨实例复用与并发竞争读回。
 *
 * @author kewen
 * @since 2026-12-07
 */
class SamlSigningKeyManagerTest {

    @Test
    void generatesKeyAndReusesItFromStateStore() {
        ApplicationPluginStateService store = SamlTestSupport.stateService();
        ObjectMapper objectMapper = new ObjectMapper();

        SamlSigningKeyManager first = new SamlSigningKeyManager(store, objectMapper);
        SamlSigningKeyManager second = new SamlSigningKeyManager(store, objectMapper);

        assertThat(first.key().privateKey().getAlgorithm()).isEqualTo("RSA");
        assertThat(first.key().certificate()).isNotNull();
        assertThat(first.key().certificate().getSubjectX500Principal().getName())
                .contains("CN=identity-hub-saml");
        assertThat(second.certificateBase64()).isEqualTo(first.certificateBase64());
        assertThat(second.key().privateKey().getEncoded()).isEqualTo(first.key().privateKey().getEncoded());
    }

    @Test
    void loadsWinningKeyWhenPutIfAbsentLosesRace() {
        ApplicationPluginStateService seedStore = SamlTestSupport.stateService();
        SamlSigningKeyManager winner = new SamlSigningKeyManager(seedStore, new ObjectMapper());
        String existingBundle = seedStore.get("saml", "global", "saml-idp-signing").orElseThrow();

        ApplicationPluginStateService racingStore = new ApplicationPluginStateService() {
            private int reads;

            @Override
            public Optional<String> get(String pluginId, String scope, String stateKey) {
                reads++;
                return reads == 1 ? Optional.empty() : Optional.of(existingBundle);
            }

            @Override
            public void put(String pluginId, String scope, String stateKey, String value) {
                throw new AssertionError("put must not be called during first initialization");
            }

            @Override
            public boolean putIfAbsent(String pluginId, String scope, String stateKey, String value) {
                return false;
            }

            @Override
            public boolean compareAndSet(String pluginId, String scope, String stateKey,
                                         String expectedValue, String newValue) {
                return false;
            }
        };

        SamlSigningKeyManager loser = new SamlSigningKeyManager(racingStore, new ObjectMapper());

        assertThat(loser.certificateBase64()).isEqualTo(winner.certificateBase64());
        assertThat(loser.key().privateKey().getEncoded()).isEqualTo(winner.key().privateKey().getEncoded());
    }

    @Test
    void certificateIsCurrentlyValid() throws Exception {
        SamlSigningKeyManager service = new SamlSigningKeyManager(SamlTestSupport.stateService(), new ObjectMapper());

        service.key().certificate().checkValidity();
        assertThat(service.certificateBase64()).isNotBlank();
    }

    @Test
    void rotatesPublishesNextAndKeepsActiveSigning() {
        SamlSigningKeyManager service = new SamlSigningKeyManager(SamlTestSupport.stateService(), new ObjectMapper());
        String activeCertificate = service.certificateBase64();

        SigningKeyDescriptor next = service.rotate();

        assertThat(next.status()).isEqualTo(SigningKeyStatus.NEXT);
        assertThat(service.certificateBase64()).isEqualTo(activeCertificate);
        assertThat(service.publishedIdpKeys()).hasSize(2);
    }

    @Test
    void activatesNextAndSwitchesSigningCertificate() {
        SamlSigningKeyManager service = new SamlSigningKeyManager(SamlTestSupport.stateService(), new ObjectMapper());
        String oldCertificate = service.certificateBase64();
        String oldKeyId = service.listKeys().get(0).keyId();
        String nextKeyId = service.rotate().keyId();

        service.activate(nextKeyId);

        assertThat(service.certificateBase64()).isNotEqualTo(oldCertificate);
        assertThat(service.publishedIdpKeys()).hasSize(2);
        assertThat(service.listKeys())
                .filteredOn(key -> key.keyId().equals(oldKeyId))
                .extracting(SigningKeyDescriptor::status)
                .containsExactly(SigningKeyStatus.RETIRED);
    }

    @Test
    void disablesRetiredAndDestroysWithoutLosingPublicCertificate() {
        SamlSigningKeyManager service = new SamlSigningKeyManager(SamlTestSupport.stateService(), new ObjectMapper());
        String oldKeyId = service.listKeys().get(0).keyId();
        String nextKeyId = service.rotate().keyId();
        service.activate(nextKeyId);

        SigningKeyDescriptor disabled = service.disable(oldKeyId);

        assertThat(disabled.status()).isEqualTo(SigningKeyStatus.DISABLED);
        assertThat(service.publishedIdpKeys()).hasSize(1);
        SigningKeyDescriptor destroyed = service.destroy(oldKeyId);
        assertThat(destroyed.status()).isEqualTo(SigningKeyStatus.DESTROYED);
        assertThat(destroyed.publicMaterial()).contains("BEGIN CERTIFICATE");
    }

    @Test
    void emergencyRotationRemovesOldCertificate() {
        SamlSigningKeyManager service = new SamlSigningKeyManager(SamlTestSupport.stateService(), new ObjectMapper());
        String oldKeyId = service.listKeys().get(0).keyId();
        String nextKeyId = service.rotate().keyId();

        SigningKeyDescriptor activated = service.emergencyRotate("PRIVATE_KEY_LEAK");

        assertThat(activated.keyId()).isEqualTo(nextKeyId);
        assertThat(service.publishedIdpKeys()).hasSize(1);
        assertThat(service.listKeys())
                .filteredOn(key -> key.keyId().equals(oldKeyId))
                .extracting(SigningKeyDescriptor::status, SigningKeyDescriptor::reason)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(
                        SigningKeyStatus.DISABLED, "PRIVATE_KEY_LEAK"));
    }

    @Test
    void rejectsLegacyBundleWithoutMigration() {
        ObjectMapper objectMapper = new ObjectMapper();
        SamlSigningKeyManager seed = new SamlSigningKeyManager(SamlTestSupport.stateService(), objectMapper);
        SamlSigningKeyManager.SamlIdpKey key = seed.key();
        ObjectNode legacy = objectMapper.createObjectNode();
        legacy.put("privateKey", Base64.getEncoder().encodeToString(key.privateKey().getEncoded()));
        legacy.put("certificate", key.certificateBase64());
        ApplicationPluginStateService store = SamlTestSupport.stateService();
        store.put("saml", "global", "saml-idp-signing", objectMapper.writeValueAsString(legacy));

        assertThatThrownBy(() -> new SamlSigningKeyManager(store, objectMapper))
                .isInstanceOf(SigningKeyException.class)
                .hasMessageContaining("unsupported format");
    }
}
