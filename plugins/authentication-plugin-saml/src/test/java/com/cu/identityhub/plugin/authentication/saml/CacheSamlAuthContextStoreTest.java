package com.cu.identityhub.plugin.authentication.saml;

import com.cu.identityhub.core.cache.MapCache;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * SAML 协议上下文 scoped cache 实现测试。
 *
 * @author kewen
 * @since 2026-12-08
 */
class CacheSamlAuthContextStoreTest {

    private final CacheSamlAuthContextStore store =
            new CacheSamlAuthContextStore(new MapCache());

    @Test
    void savesAndConsumesContextOnce() {
        store.save(context("relay-1", Instant.now().plusSeconds(60).getEpochSecond()));

        assertThat(store.findByState("relay-1")).isPresent();
        assertThat(store.consumeByState("relay-1")).isEqualTo(1);
        assertThat(store.findByState("relay-1")).isEmpty();
        assertThat(store.consumeByState("relay-1")).isZero();
    }

    @Test
    void expiredContextIsTreatedAsMissing() {
        store.save(context("relay-2", Instant.now().minusSeconds(1).getEpochSecond()));

        assertThat(store.findByState("relay-2")).isEmpty();
        assertThat(store.consumeByState("relay-2")).isZero();
    }

    private SamlAuthContext context(String state, long expiresAt) {
        SamlAuthContext context = new SamlAuthContext();
        context.setTraceId("trace-1");
        context.setState(state);
        context.setRequestId("request-1");
        context.setCreatedAt(Instant.now().getEpochSecond());
        context.setExpiresAt(expiresAt);
        return context;
    }
}
