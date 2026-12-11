package com.cu.identityhub.plugin.application.oidc;

import com.cu.identityhub.plugin.application.core.host.ApplicationPluginStateService;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyDescriptor;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyException;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyStatus;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.SignedJWT;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 OIDC 签名密钥的持久化、稳定 kid、跨实例复用、并发竞争读回与 JWKS 公钥边界。
 *
 * @author kewen
 * @since 2026-12-07
 */
class OidcSigningKeyManagerTest {

    @Test
    void signsVerifiableIdTokenAndPublishesOnlyPublicJwks() throws Exception {
        OidcSigningKeyManager keyManager = new OidcSigningKeyManager(new InMemoryApplicationPluginStateService(), new ObjectMapper());

        String idToken = keyManager.signIdToken(
                "http://localhost:9001", "user", "client", "n1", 300,
                Map.of("preferred_username", "admin"));

        SignedJWT jwt = SignedJWT.parse(idToken);
        assertThat(jwt.verify(new RSASSAVerifier(keyManager.publicKey()))).isTrue();
        assertThat(jwt.getHeader().getKeyID()).isEqualTo(keyManager.getKeyId());
        assertThat(jwt.getJWTClaimsSet().getIssuer()).isEqualTo("http://localhost:9001");
        assertThat(jwt.getJWTClaimsSet().getSubject()).isEqualTo("user");
        assertThat(jwt.getJWTClaimsSet().getAudience()).containsExactly("client");
        assertThat(jwt.getJWTClaimsSet().getStringClaim("nonce")).isEqualTo("n1");
        assertThat(jwt.getJWTClaimsSet().getStringClaim("preferred_username")).isEqualTo("admin");

        Map<String, Object> jwks = keyManager.publicJwks();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> keys = (List<Map<String, Object>>) jwks.get("keys");
        assertThat(keys).hasSize(1);
        Map<String, Object> key = keys.get(0);
        assertThat(key).containsKeys("kty", "kid", "n", "e", "alg", "use");
        assertThat(key).doesNotContainKeys("d", "p", "q", "dp", "dq", "qi");
        assertThat(key.get("kid")).isEqualTo(keyManager.getKeyId());
        assertThat(key.get("alg")).isEqualTo("RS256");
    }

    @Test
    void verifyIdTokenAcceptsValidAndExpiredTokens() throws Exception {
        OidcSigningKeyManager keyManager = new OidcSigningKeyManager(new InMemoryApplicationPluginStateService(), new ObjectMapper());

        String valid = keyManager.signIdToken("http://localhost:9001", "E0001", "client", "n1", 300, Map.of());
        String expired = keyManager.signIdToken("http://localhost:9001", "E0001", "client", "n1", -3600, Map.of());

        // 过期 token 仍可验签：登出 hint 允许过期，过期与否不由验签方法判定。
        assertThat(keyManager.verifyIdToken(valid)).isPresent();
        assertThat(keyManager.verifyIdToken(expired).orElseThrow().getSubject()).isEqualTo("E0001");
    }

    @Test
    void verifyIdTokenRejectsTamperedToken() {
        OidcSigningKeyManager keyManager = new OidcSigningKeyManager(new InMemoryApplicationPluginStateService(), new ObjectMapper());
        String token = keyManager.signIdToken("http://localhost:9001", "E0001", "client", "n1", 300, Map.of());

        String[] parts = token.split("\\.");
        char[] payload = parts[1].toCharArray();
        payload[0] = payload[0] == 'A' ? 'B' : 'A';
        String tampered = parts[0] + "." + new String(payload) + "." + parts[2];

        assertThat(keyManager.verifyIdToken(tampered)).isEmpty();
        assertThat(keyManager.verifyIdToken("not-a-jwt")).isEmpty();
    }

    @Test
    void verifyIdTokenRejectsTokensFromDisabledKey() {
        OidcSigningKeyManager keyManager = new OidcSigningKeyManager(new InMemoryApplicationPluginStateService(), new ObjectMapper());
        String oldToken = keyManager.signIdToken("http://localhost:9001", "E0001", "client", "n1", 300, Map.of());
        String oldKeyId = keyManager.getKeyId();

        SigningKeyDescriptor next = keyManager.rotate();
        keyManager.activate(next.keyId());
        assertThat(keyManager.verifyIdToken(oldToken)).isPresent();

        keyManager.disable(oldKeyId);
        assertThat(keyManager.verifyIdToken(oldToken)).isEmpty();
    }

    @Test
    void reusesPersistedKeyAcrossInstances() {
        ApplicationPluginStateService store = new InMemoryApplicationPluginStateService();

        OidcSigningKeyManager first = new OidcSigningKeyManager(store, new ObjectMapper());
        OidcSigningKeyManager second = new OidcSigningKeyManager(store, new ObjectMapper());

        assertThat(store.get(OidcApplicationPlugin.PLUGIN_ID, "global", "oidc-id-token-signing")).isPresent();
        assertThat(second.getKeyId()).isEqualTo(first.getKeyId());
        assertThat(second.publicKey().toJSONString()).isEqualTo(first.publicKey().toJSONString());
    }

    @Test
    void usesThumbprintAsStableKeyId() throws Exception {
        OidcSigningKeyManager keyManager = new OidcSigningKeyManager(new InMemoryApplicationPluginStateService(), new ObjectMapper());

        assertThat(keyManager.getKeyId())
                .isEqualTo(keyManager.publicKey().computeThumbprint().toString());
    }

    @Test
    void loadsWinningKeyWhenPutIfAbsentLosesRace() {
        ApplicationPluginStateService seedStore = new InMemoryApplicationPluginStateService();
        OidcSigningKeyManager winner = new OidcSigningKeyManager(seedStore, new ObjectMapper());
        String existingBundle = seedStore
                .get(OidcApplicationPlugin.PLUGIN_ID, "global", "oidc-id-token-signing")
                .orElseThrow();

        AtomicInteger reads = new AtomicInteger();
        ApplicationPluginStateService racingStore = new ApplicationPluginStateService() {
            @Override
            public Optional<String> get(String pluginId, String scope, String stateKey) {
                return reads.incrementAndGet() == 1 ? Optional.empty() : Optional.of(existingBundle);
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

        OidcSigningKeyManager loser = new OidcSigningKeyManager(racingStore, new ObjectMapper());

        assertThat(loser.getKeyId()).isEqualTo(winner.getKeyId());
        assertThat(loser.publicKey().toJSONString()).isEqualTo(winner.publicKey().toJSONString());
    }

    @Test
    void rotatesPublishesNextAndKeepsActiveSigning() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        OidcSigningKeyManager keyManager = new OidcSigningKeyManager(new InMemoryApplicationPluginStateService(), objectMapper);
        String oldKid = keyManager.getKeyId();

        SigningKeyDescriptor next = keyManager.rotate();

        assertThat(next.status()).isEqualTo(SigningKeyStatus.NEXT);
        assertThat(keyManager.getKeyId()).isEqualTo(oldKid);
        assertThat(jwksKeys(keyManager)).hasSize(2);
        String idToken = keyManager.signIdToken("issuer", "user", "client", "nonce", 300, Map.of());
        assertThat(SignedJWT.parse(idToken).getHeader().getKeyID()).isEqualTo(oldKid);
    }

    @Test
    void activatesNextAndPublishesBothKeys() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        OidcSigningKeyManager keyManager = new OidcSigningKeyManager(new InMemoryApplicationPluginStateService(), objectMapper);
        String oldKid = keyManager.getKeyId();
        String nextKid = keyManager.rotate().keyId();

        keyManager.activate(nextKid);

        assertThat(keyManager.getKeyId()).isEqualTo(nextKid);
        assertThat(jwksKeys(keyManager)).hasSize(2);
        assertThat(keyManager.listKeys())
                .filteredOn(key -> key.keyId().equals(oldKid))
                .extracting(SigningKeyDescriptor::status)
                .containsExactly(SigningKeyStatus.RETIRED);
    }

    @Test
    void disablesRetiredAndRemovesFromJwks() {
        ObjectMapper objectMapper = new ObjectMapper();
        OidcSigningKeyManager keyManager = new OidcSigningKeyManager(new InMemoryApplicationPluginStateService(), objectMapper);
        String oldKid = keyManager.getKeyId();
        String nextKid = keyManager.rotate().keyId();
        keyManager.activate(nextKid);

        SigningKeyDescriptor disabled = keyManager.disable(oldKid);

        assertThat(disabled.status()).isEqualTo(SigningKeyStatus.DISABLED);
        assertThat(jwksKeys(keyManager)).hasSize(1);
        SigningKeyDescriptor destroyed = keyManager.destroy(oldKid);
        assertThat(destroyed.status()).isEqualTo(SigningKeyStatus.DESTROYED);
        assertThat(destroyed.publicMaterial()).isNotBlank();
    }

    @Test
    void emergencyRotationRemovesOldKey() {
        ObjectMapper objectMapper = new ObjectMapper();
        OidcSigningKeyManager keyManager = new OidcSigningKeyManager(new InMemoryApplicationPluginStateService(), objectMapper);
        String oldKid = keyManager.getKeyId();
        String nextKid = keyManager.rotate().keyId();

        SigningKeyDescriptor activated = keyManager.emergencyRotate("PRIVATE_KEY_LEAK");

        assertThat(activated.keyId()).isEqualTo(nextKid);
        assertThat(keyManager.getKeyId()).isEqualTo(nextKid);
        assertThat(jwksKeys(keyManager)).hasSize(1);
        assertThat(keyManager.listKeys())
                .filteredOn(key -> key.keyId().equals(oldKid))
                .extracting(SigningKeyDescriptor::status, SigningKeyDescriptor::reason)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(
                        SigningKeyStatus.DISABLED, "PRIVATE_KEY_LEAK"));
    }

    @Test
    void rejectsLegacySingleKeyStateWithoutMigration() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        ApplicationPluginStateService store = new InMemoryApplicationPluginStateService();
        RSAKey legacy = new RSAKeyGenerator(2048)
                .keyUse(KeyUse.SIGNATURE)
                .algorithm(JWSAlgorithm.RS256)
                .keyID("legacy-kid")
                .generate();
        store.put("oidc", "global", "oidc-id-token-signing", legacy.toJSONString());

        assertThatThrownBy(() -> new OidcSigningKeyManager(store, objectMapper))
                .isInstanceOf(SigningKeyException.class)
                .hasMessageContaining("unsupported format");
    }

    @Test
    void retiredPublicKeyVerifiesOldIdTokenAfterRotation() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        OidcSigningKeyManager keyManager = new OidcSigningKeyManager(new InMemoryApplicationPluginStateService(), objectMapper);
        String oldKid = keyManager.getKeyId();
        String oldIdToken = keyManager.signIdToken("issuer", "user", "client", "old", 300, Map.of());
        String nextKid = keyManager.rotate().keyId();
        keyManager.activate(nextKid);
        String newIdToken = keyManager.signIdToken("issuer", "user", "client", "new", 300, Map.of());

        JWKSet jwks = JWKSet.parse(keyManager.publicJwks());
        RSAKey oldKey = (RSAKey) jwks.getKeyByKeyId(oldKid);
        RSAKey newKey = (RSAKey) jwks.getKeyByKeyId(nextKid);

        assertThat(SignedJWT.parse(oldIdToken).verify(new RSASSAVerifier(oldKey))).isTrue();
        assertThat(SignedJWT.parse(newIdToken).verify(new RSASSAVerifier(newKey))).isTrue();
        assertThat(SignedJWT.parse(newIdToken).getHeader().getKeyID()).isEqualTo(nextKid);
    }

    @Test
    void concurrentRotationsLeaveSingleNextKey() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        ApplicationPluginStateService store = new InMemoryApplicationPluginStateService();
        OidcSigningKeyManager first = new OidcSigningKeyManager(store, objectMapper);
        OidcSigningKeyManager second = new OidcSigningKeyManager(store, objectMapper);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<SigningKeyDescriptor>> futures = List.of(
                    executor.submit(() -> first.rotate()),
                    executor.submit(() -> second.rotate()));
            int successes = 0;
            for (Future<SigningKeyDescriptor> future : futures) {
                try {
                    future.get();
                    successes++;
                } catch (ExecutionException e) {
                    assertThat(e.getCause()).isInstanceOf(SigningKeyException.class);
                }
            }
            assertThat(successes).isEqualTo(1);
            assertThat(first.listKeys())
                    .filteredOn(key -> key.status() == SigningKeyStatus.NEXT)
                    .hasSize(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> jwksKeys(OidcSigningKeyManager keyManager) {
        return (List<Map<String, Object>>) keyManager.publicJwks().get("keys");
    }
}
