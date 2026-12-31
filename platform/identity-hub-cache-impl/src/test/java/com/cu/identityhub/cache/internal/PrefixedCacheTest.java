package com.cu.identityhub.cache.internal;

import com.cu.identityhub.cache.CacheKeyFactory;
import com.cu.identityhub.cache.PrefixedCache;
import com.cu.identityhub.cache.Cache;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * PrefixedCache 与 CacheKeyFactory 的命名空间、key 校验测试。
 *
 * @author kewen
 * @since 2026-12-08
 */
class PrefixedCacheTest {

    private final Cache delegate = new InMemoryCache(
            new ObjectMapper(), 100, Duration.ZERO, Clock.systemUTC());

    private final PrefixedCache cache = new CacheKeyFactory("ih")
            .scoped(delegate, "sso", "login-state", "0", "v1");

    @Test
    void prefixesBusinessKeys() {
        cache.put("LS_1", "value", Instant.now().plusSeconds(30));

        assertThat(delegate.get("ih:sso:login-state:0:v1:LS_1", String.class)).isPresent();
        assertThat(cache.get("LS_1", String.class).map(entry -> entry.value())).contains("value");
    }

    @Test
    void normalizesMissingTrailingColon() {
        PrefixedCache custom = new PrefixedCache(delegate, "ih:custom");
        custom.put("key", "value", Instant.now().plusSeconds(30));

        assertThat(delegate.get("ih:custom:key", String.class)).isPresent();
    }

    @Test
    void rejectsInvalidBusinessKeys() {
        assertThatThrownBy(() -> cache.put("", "value", Instant.now().plusSeconds(30)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cache.put(":key", "value", Instant.now().plusSeconds(30)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cache.put("a::b", "value", Instant.now().plusSeconds(30)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cache.put("a b", "value", Instant.now().plusSeconds(30)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cache.put("a\nb", "value", Instant.now().plusSeconds(30)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cache.put("x".repeat(201), "value", Instant.now().plusSeconds(30)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void businessKeyCannotChangeNamespace() {
        cache.put("../sso:login-state", "value", Instant.now().plusSeconds(30));

        assertThat(delegate.get("ih:sso:login-state:0:v1:../sso:login-state", String.class)).isPresent();
    }

    @Test
    void scopesDoNotSeeEachOther() {
        Cache other = new CacheKeyFactory("ih")
                .scoped(delegate, "sso", "auth-trace", "0", "v1");
        cache.put("same-key", "login", Instant.now().plusSeconds(30));

        assertThat(cache.get("same-key", String.class).map(entry -> entry.value())).contains("login");
        assertThat(other.get("same-key", String.class)).isEmpty();
    }

    @Test
    void rejectsInvalidNamespaceSegments() {
        CacheKeyFactory factory = new CacheKeyFactory("ih");
        assertThatThrownBy(() -> factory.scoped(delegate, "bad:domain", "component", "0", "v1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> factory.scoped(delegate, "sso", "", "0", "v1"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
