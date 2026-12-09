package com.cu.sso.application.oidc;

import com.cu.sso.application.core.host.ApplicationPluginStateStore;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 OIDC 签名密钥的持久化、稳定 kid、跨实例复用、并发竞争读回与 JWKS 公钥边界。
 *
 * @author kewen
 * @since 2026-12-07
 */
class OidcKeyServiceTest {

    @Test
    void signsVerifiableIdTokenAndPublishesOnlyPublicJwks() throws Exception {
        OidcKeyService keyService = new OidcKeyService(new InMemoryApplicationPluginStateStore());

        String idToken = keyService.signIdToken(
                "http://localhost:9001", "user", "client", "n1", 300,
                Map.of("preferred_username", "admin"));

        SignedJWT jwt = SignedJWT.parse(idToken);
        assertThat(jwt.verify(new RSASSAVerifier(keyService.publicKey()))).isTrue();
        assertThat(jwt.getHeader().getKeyID()).isEqualTo(keyService.getKeyId());
        assertThat(jwt.getJWTClaimsSet().getIssuer()).isEqualTo("http://localhost:9001");
        assertThat(jwt.getJWTClaimsSet().getSubject()).isEqualTo("user");
        assertThat(jwt.getJWTClaimsSet().getAudience()).containsExactly("client");
        assertThat(jwt.getJWTClaimsSet().getStringClaim("nonce")).isEqualTo("n1");
        assertThat(jwt.getJWTClaimsSet().getStringClaim("preferred_username")).isEqualTo("admin");

        Map<String, Object> jwks = keyService.publicJwks();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> keys = (List<Map<String, Object>>) jwks.get("keys");
        assertThat(keys).hasSize(1);
        Map<String, Object> key = keys.get(0);
        assertThat(key).containsKeys("kty", "kid", "n", "e", "alg", "use");
        assertThat(key).doesNotContainKeys("d", "p", "q", "dp", "dq", "qi");
        assertThat(key.get("kid")).isEqualTo(keyService.getKeyId());
        assertThat(key.get("alg")).isEqualTo("RS256");
    }

    @Test
    void reusesPersistedKeyAcrossInstances() {
        ApplicationPluginStateStore store = new InMemoryApplicationPluginStateStore();

        OidcKeyService first = new OidcKeyService(store);
        OidcKeyService second = new OidcKeyService(store);

        assertThat(store.get(OidcApplicationPlugin.PLUGIN_ID, "global", "oidc-id-token-signing")).isPresent();
        assertThat(second.getKeyId()).isEqualTo(first.getKeyId());
        assertThat(second.publicKey().toJSONString()).isEqualTo(first.publicKey().toJSONString());
    }

    @Test
    void usesThumbprintAsStableKeyId() throws Exception {
        OidcKeyService keyService = new OidcKeyService(new InMemoryApplicationPluginStateStore());

        assertThat(keyService.getKeyId())
                .isEqualTo(keyService.publicKey().computeThumbprint().toString());
    }

    @Test
    void loadsWinningKeyWhenPutIfAbsentLosesRace() {
        ApplicationPluginStateStore seedStore = new InMemoryApplicationPluginStateStore();
        OidcKeyService winner = new OidcKeyService(seedStore);
        String existingBundle = seedStore
                .get(OidcApplicationPlugin.PLUGIN_ID, "global", "oidc-id-token-signing")
                .orElseThrow();

        AtomicInteger reads = new AtomicInteger();
        ApplicationPluginStateStore racingStore = new ApplicationPluginStateStore() {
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
        };

        OidcKeyService loser = new OidcKeyService(racingStore);

        assertThat(loser.getKeyId()).isEqualTo(winner.getKeyId());
        assertThat(loser.publicKey().toJSONString()).isEqualTo(winner.publicKey().toJSONString());
    }
}
