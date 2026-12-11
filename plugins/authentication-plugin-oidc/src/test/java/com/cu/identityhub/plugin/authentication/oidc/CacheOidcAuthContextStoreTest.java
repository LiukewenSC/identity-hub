package com.cu.identityhub.plugin.authentication.oidc;

import com.cu.identityhub.core.cache.MapCache;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * OIDC 协议上下文 scoped cache 实现测试。
 *
 * @author kewen
 * @since 2026-12-08
 */
class CacheOidcAuthContextStoreTest {

    private final CacheOidcAuthContextStore store =
            new CacheOidcAuthContextStore(new MapCache());

    @Test
    void savesAndConsumesContextOnce() {
        OidcAuthContext context = context("state-1", Instant.now().plusSeconds(60).getEpochSecond());

        store.save(context);

        assertThat(store.findByState("state-1")).isPresent();
        assertThat(store.consumeByState("state-1")).isEqualTo(1);
        assertThat(store.findByState("state-1")).isEmpty();
        assertThat(store.consumeByState("state-1")).isZero();
    }

    @Test
    void expiredContextIsTreatedAsMissing() {
        store.save(context("state-2", Instant.now().minusSeconds(1).getEpochSecond()));

        assertThat(store.findByState("state-2")).isEmpty();
        assertThat(store.consumeByState("state-2")).isZero();
    }

    private OidcAuthContext context(String state, long expiresAt) {
        OidcAuthContext context = new OidcAuthContext();
        context.setTraceId("trace-1");
        context.setState(state);
        context.setNonce("nonce");
        context.setCodeVerifier("verifier");
        context.setCreatedAt(Instant.now().getEpochSecond());
        context.setExpiresAt(expiresAt);
        return context;
    }
}
