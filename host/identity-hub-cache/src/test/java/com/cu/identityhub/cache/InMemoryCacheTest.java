package com.cu.identityhub.cache;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.core.cache.CacheException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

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
    void concurrentPutDoesNotExceedCapacity() throws Exception {
        int capacity = 50;
        InMemoryCache cache = new InMemoryCache(new ObjectMapper(), capacity,
                Duration.ZERO, Clock.systemUTC());
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        runConcurrently(20, index -> {
            for (int i = 0; i < 20; i++) {
                try {
                    cache.put("key-" + index + "-" + i, "value", Instant.now().plusSeconds(30));
                    succeeded.incrementAndGet();
                } catch (CacheException e) {
                    rejected.incrementAndGet();
                }
            }
        });

        assertThat(cache.size()).isEqualTo(capacity);
        assertThat(succeeded.get()).isEqualTo(capacity);
        assertThat(rejected.get()).isEqualTo(400 - capacity);
    }

    @Test
    void concurrentPutIfAbsentWithDistinctKeysDoesNotExceedCapacity() throws Exception {
        int capacity = 30;
        InMemoryCache cache = new InMemoryCache(new ObjectMapper(), capacity,
                Duration.ZERO, Clock.systemUTC());
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        runConcurrently(12, index -> {
            for (int i = 0; i < 15; i++) {
                try {
                    if (cache.putIfAbsent(
                            "key-" + index + "-" + i, "value", Instant.now().plusSeconds(30))) {
                        succeeded.incrementAndGet();
                    }
                } catch (CacheException e) {
                    rejected.incrementAndGet();
                }
            }
        });

        assertThat(cache.size()).isEqualTo(capacity);
        assertThat(succeeded.get()).isEqualTo(capacity);
        assertThat(rejected.get()).isEqualTo(180 - capacity);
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

    /** 并发执行工作：所有线程就绪后同时开始，等待全部完成。 */
    private static void runConcurrently(int threads, ConcurrentWork work) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        try {
            for (int i = 0; i < threads; i++) {
                int index = i;
                executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    work.run(index);
                    return null;
                });
            }
            ready.await();
            start.countDown();
            executor.shutdown();
            assertThat(executor.awaitTermination(30, TimeUnit.SECONDS)).isTrue();
        } finally {
            executor.shutdownNow();
        }
    }

    /** 并发工作单元。 */
    @FunctionalInterface
    private interface ConcurrentWork {

        /** 执行编号为 index 的线程工作。 */
        void run(int index) throws Exception;
    }
}
