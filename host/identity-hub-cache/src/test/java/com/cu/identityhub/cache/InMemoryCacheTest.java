package com.cu.identityhub.cache;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.core.cache.CacheException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * InMemoryCache 的契约与容量、清理行为测试。
 *
 * @author kewen
 * @since 2026-12-08
 */
class InMemoryCacheTest extends CacheContractTest {

    @Override
    protected Cache createCache() {
        return new InMemoryCache(new ObjectMapper(), 10_000, Duration.ZERO, Clock.systemUTC());
    }

    @Test
    void backgroundCleanupRemovesExpiredEntries() throws InterruptedException {
        InMemoryCache cache = new InMemoryCache(new ObjectMapper(), 100,
                Duration.ofMillis(50), Clock.systemUTC());
        cache.put("expired", "value", Instant.now().plusMillis(50));

        Thread.sleep(300);

        assertThat(cache.size()).isZero();
        cache.close();
    }

    @Test
    void capacityLimitRejectsNewEntriesWithoutEvictingExisting() {
        InMemoryCache cache = new InMemoryCache(new ObjectMapper(), 2,
                Duration.ZERO, Clock.systemUTC());
        cache.put("one", "value", Instant.now().plusSeconds(30));
        cache.put("two", "value", Instant.now().plusSeconds(30));

        assertThatThrownBy(() -> cache.put("three", "value", Instant.now().plusSeconds(30)))
                .isInstanceOf(CacheException.class);
        assertThat(cache.get("one", String.class)).isPresent();
        assertThat(cache.get("two", String.class)).isPresent();
    }

    @Test
    void expiredEntriesAreReclaimedBeforeCapacityCheck() throws InterruptedException {
        InMemoryCache cache = new InMemoryCache(new ObjectMapper(), 1,
                Duration.ZERO, Clock.systemUTC());
        cache.put("expired", "value", Instant.now().plusMillis(50));

        Thread.sleep(100);

        cache.put("fresh", "value", Instant.now().plusSeconds(30));
        assertThat(cache.get("fresh", String.class)).isPresent();
    }

    @Test
    void incrementPreservesOriginalExpiry() throws InterruptedException {
        InMemoryCache cache = new InMemoryCache(new ObjectMapper(), 10,
                Duration.ZERO, Clock.systemUTC());
        cache.increment("counter", 1, Instant.now().plusMillis(100));
        cache.increment("counter", 1, Instant.now().plusSeconds(30));

        Thread.sleep(250);

        assertThat(cache.get("counter", Long.class)).isEmpty();
    }

    @Test
    void replaceOnExpiredEntryReturnsFalse() throws InterruptedException {
        InMemoryCache cache = new InMemoryCache(new ObjectMapper(), 10,
                Duration.ZERO, Clock.systemUTC());
        var entry = cache.put("expired", "value", Instant.now().plusMillis(50));

        Thread.sleep(100);

        assertThat(cache.replace("expired", entry.revision(), "new", Instant.now().plusSeconds(30)))
                .isFalse();
    }
}
