package com.cu.identityhub.cache;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.core.cache.CacheEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 缓存实现共享契约测试：memory 与 Redis 实现运行同一套用例。
 *
 * @author kewen
 * @since 2026-12-08
 */
abstract class CacheContractTest {

    /** 当前测试使用的缓存实例。 */
    private Cache cache;

    /** 每个测试创建独立缓存实例。 */
    @BeforeEach
    void setUpCache() {
        cache = createCache();
    }

    /** 创建被测缓存实例。 */
    protected abstract Cache createCache();

    /** 返回当前测试的缓存实例。 */
    protected final Cache cache() {
        return cache;
    }

    @Test
    void putAndGetReturnsValueAndRevision() {
        CacheEntry<String> entry = cache().put("put-get", "value", Instant.now().plusSeconds(30));

        assertThat(entry.value()).isEqualTo("value");
        assertThat(entry.revision()).isNotBlank();

        Optional<CacheEntry<String>> loaded = cache().get("put-get", String.class);
        assertThat(loaded).isPresent();
        assertThat(loaded.orElseThrow().value()).isEqualTo("value");
        assertThat(loaded.orElseThrow().revision()).isEqualTo(entry.revision());
    }

    @Test
    void putGeneratesNewRevision() {
        CacheEntry<String> first = cache().put("revision", "one", Instant.now().plusSeconds(30));
        CacheEntry<String> second = cache().put("revision", "two", Instant.now().plusSeconds(30));

        assertThat(second.revision()).isNotEqualTo(first.revision());
    }

    @Test
    void replaceOnlyWithMatchingRevision() {
        CacheEntry<String> entry = cache().put("replace", "old", Instant.now().plusSeconds(30));

        assertThat(cache().replace("replace", "wrong", "new", Instant.now().plusSeconds(30))).isFalse();
        assertThat(cache().get("replace", String.class).orElseThrow().value()).isEqualTo("old");

        assertThat(cache().replace("replace", entry.revision(), "new", Instant.now().plusSeconds(30))).isTrue();
        assertThat(cache().get("replace", String.class).orElseThrow().value()).isEqualTo("new");
    }

    @Test
    void deleteRemovesEntry() {
        cache().put("delete", "value", Instant.now().plusSeconds(30));

        assertThat(cache().delete("delete")).isTrue();
        assertThat(cache().get("delete", String.class)).isEmpty();
        assertThat(cache().delete("delete")).isFalse();
    }

    @Test
    void getAndDeleteReturnsValueOnce() {
        cache().put("get-and-delete", "value", Instant.now().plusSeconds(30));

        assertThat(cache().getAndDelete("get-and-delete", String.class)).contains("value");
        assertThat(cache().getAndDelete("get-and-delete", String.class)).isEmpty();
    }

    @Test
    void putIfAbsentOnlyInsertsOnce() {
        assertThat(cache().putIfAbsent("put-if-absent", "first", Instant.now().plusSeconds(30))).isTrue();
        assertThat(cache().putIfAbsent("put-if-absent", "second", Instant.now().plusSeconds(30))).isFalse();
        assertThat(cache().get("put-if-absent", String.class).orElseThrow().value()).isEqualTo("first");
    }

    @Test
    void incrementInitializesAndAccumulates() {
        assertThat(cache().increment("counter", 2, Instant.now().plusSeconds(30))).isEqualTo(2);
        assertThat(cache().increment("counter", 3, Instant.now().plusSeconds(30))).isEqualTo(5);
    }

    @Test
    void getReturnsEmptyAfterExpiry() throws InterruptedException {
        cache().put("expired", "value", Instant.now().plusMillis(100));

        Thread.sleep(250);

        assertThat(cache().get("expired", String.class)).isEmpty();
    }

    @Test
    void expireAtChangesDeadline() throws InterruptedException {
        cache().put("expire-at", "value", Instant.now().plusSeconds(30));
        assertThat(cache().expireAt("expire-at", Instant.now().plusMillis(100))).isTrue();

        Thread.sleep(250);

        assertThat(cache().get("expire-at", String.class)).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void valueIsolationPreventsSharedMutableObjects() {
        Map<String, String> value = new HashMap<>();
        value.put("text", "original");
        cache().put("isolation", value, Instant.now().plusSeconds(30));

        Map<String, String> firstRead = (Map<String, String>) cache()
                .get("isolation", Map.class).orElseThrow().value();
        firstRead.put("text", "changed");

        Map<String, String> secondRead = (Map<String, String>) cache()
                .get("isolation", Map.class).orElseThrow().value();
        assertThat(secondRead.get("text")).isEqualTo("original");
    }

    @Test
    void concurrentGetAndDeleteHasSingleWinner() throws Exception {
        cache().put("concurrent-consume", "value", Instant.now().plusSeconds(30));
        int threads = 12;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger winners = new AtomicInteger();
        List<java.util.concurrent.Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(executor.submit(() -> {
                ready.countDown();
                start.await();
                if (cache().getAndDelete("concurrent-consume", String.class).isPresent()) {
                    winners.incrementAndGet();
                }
                return null;
            }));
        }
        ready.await();
        start.countDown();
        for (java.util.concurrent.Future<?> future : futures) {
            future.get();
        }
        executor.shutdownNow();

        assertThat(winners.get()).isEqualTo(1);
    }

    @Test
    void concurrentReplaceHasSingleWinner() throws Exception {
        CacheEntry<String> entry = cache().put("concurrent-replace", "old", Instant.now().plusSeconds(30));
        int threads = 12;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger winners = new AtomicInteger();
        List<java.util.concurrent.Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(executor.submit(() -> {
                ready.countDown();
                start.await();
                if (cache().replace("concurrent-replace", entry.revision(), "new", Instant.now().plusSeconds(30))) {
                    winners.incrementAndGet();
                }
                return null;
            }));
        }
        ready.await();
        start.countDown();
        for (java.util.concurrent.Future<?> future : futures) {
            future.get();
        }
        executor.shutdownNow();

        assertThat(winners.get()).isEqualTo(1);
    }

    @Test
    void concurrentPutIfAbsentHasSingleWinner() throws Exception {
        int threads = 12;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger winners = new AtomicInteger();
        List<java.util.concurrent.Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(executor.submit(() -> {
                ready.countDown();
                start.await();
                if (cache().putIfAbsent("concurrent-insert", "value", Instant.now().plusSeconds(30))) {
                    winners.incrementAndGet();
                }
                return null;
            }));
        }
        ready.await();
        start.countDown();
        for (java.util.concurrent.Future<?> future : futures) {
            future.get();
        }
        executor.shutdownNow();

        assertThat(winners.get()).isEqualTo(1);
    }

    @Test
    void concurrentIncrementIsExact() throws Exception {
        int threads = 8;
        int incrementsPerThread = 50;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<java.util.concurrent.Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(executor.submit(() -> {
                ready.countDown();
                start.await();
                for (int j = 0; j < incrementsPerThread; j++) {
                    cache().increment("concurrent-counter", 1, Instant.now().plusSeconds(30));
                }
                return null;
            }));
        }
        ready.await();
        start.countDown();
        for (java.util.concurrent.Future<?> future : futures) {
            future.get();
        }
        executor.shutdownNow();

        assertThat(cache().get("concurrent-counter", Long.class).map(CacheEntry::value))
                .contains((long) threads * incrementsPerThread);
    }

}
