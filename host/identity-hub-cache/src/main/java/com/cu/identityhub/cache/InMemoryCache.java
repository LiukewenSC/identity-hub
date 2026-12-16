package com.cu.identityhub.cache;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.core.cache.CacheException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 进程内缓存实现：只适用于开发、测试或单实例运行。
 *
 * <p>条目按绝对过期时间保存，读写都经过序列化/反序列化以保证值隔离；达到容量上限时
 * 拒绝新写入，不淘汰仍有效的流程状态。后台线程定期清理过期条目。</p>
 *
 * @author kewen
 * @since 2026-12-08
 */
public class InMemoryCache implements Cache, AutoCloseable {

    /** 默认清理周期。 */
    private static final Duration DEFAULT_CLEANUP_INTERVAL = Duration.ofMinutes(1);

    /** JSON 序列化器，用于值隔离。 */
    private final ObjectMapper objectMapper;

    /** 最大条目数。 */
    private final int maxEntries;

    /** 当前时钟，便于测试。 */
    private final Clock clock;

    /** 条目存储。 */
    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();

    /**
     * 容量互斥锁：新增路径的容量检查与写入必须在同一临界区完成，否则多线程可
     * 同时通过检查并突破上限。删除与过期清理只缩小条目数，不持有本锁。
     */
    private final Object capacityLock = new Object();

    /** 过期条目清理调度器；为 null 表示未启用。 */
    private final ScheduledExecutorService cleanupExecutor;

    /**
     * 使用默认清理周期与系统时钟构造缓存。
     *
     * @param objectMapper JSON 序列化器
     * @param maxEntries 最大条目数
     */
    public InMemoryCache(ObjectMapper objectMapper, int maxEntries) {
        this(objectMapper, maxEntries, DEFAULT_CLEANUP_INTERVAL, Clock.systemUTC());
    }

    /**
     * 使用指定清理周期与时钟构造缓存。
     *
     * @param objectMapper JSON 序列化器
     * @param maxEntries 最大条目数
     * @param cleanupInterval 清理周期；为 null、零或负数时关闭后台清理
     * @param clock 时钟
     */
    InMemoryCache(ObjectMapper objectMapper, int maxEntries, Duration cleanupInterval, Clock clock) {
        if (maxEntries <= 0) {
            throw new IllegalArgumentException("maxEntries must be positive");
        }
        this.objectMapper = objectMapper;
        this.maxEntries = maxEntries;
        this.clock = clock;
        if (cleanupInterval != null && !cleanupInterval.isZero() && !cleanupInterval.isNegative()) {
            this.cleanupExecutor = Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "identity-hub-memory-cache-cleanup");
                thread.setDaemon(true);
                return thread;
            });
            long millis = cleanupInterval.toMillis();
            this.cleanupExecutor.scheduleWithFixedDelay(this::purgeExpired, millis, millis, TimeUnit.MILLISECONDS);
        } else {
            this.cleanupExecutor = null;
        }
    }

    @Override
    public <T> Optional<CacheEntry<T>> get(String key, Class<T> type) {
        Entry entry = entries.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (isExpired(entry)) {
            entries.remove(key, entry);
            return Optional.empty();
        }
        return Optional.of(new CacheEntry<>(decode(entry.value(), type), entry.revision()));
    }

    @Override
    public <T> CacheEntry<T> put(String key, T value, Instant expiresAt) {
        Entry entry = newEntry(encode(value), expiresAt);
        synchronized (capacityLock) {
            ensureCapacity(key);
            entries.put(key, entry);
        }
        return new CacheEntry<>(value, entry.revision());
    }

    @Override
    public boolean replace(String key, String expectedRevision, Object value, Instant expiresAt) {
        Entry current = entries.get(key);
        if (current == null || isExpired(current)) {
            if (current != null) {
                entries.remove(key, current);
            }
            return false;
        }
        if (!current.revision().equals(expectedRevision)) {
            return false;
        }
        return entries.replace(key, current, newEntry(encode(value), expiresAt));
    }

    @Override
    public boolean delete(String key) {
        Entry current = entries.get(key);
        if (current == null) {
            return false;
        }
        if (isExpired(current)) {
            entries.remove(key, current);
            return false;
        }
        return entries.remove(key, current);
    }

    @Override
    public <T> Optional<T> getAndDelete(String key, Class<T> type) {
        Entry removed = entries.remove(key);
        if (removed == null || isExpired(removed)) {
            return Optional.empty();
        }
        return Optional.of(decode(removed.value(), type));
    }

    @Override
    public boolean putIfAbsent(String key, Object value, Instant expiresAt) {
        byte[] encoded = encode(value);
        AtomicBoolean inserted = new AtomicBoolean(false);
        synchronized (capacityLock) {
            ensureCapacity(key);
            entries.compute(key, (ignored, current) -> {
                if (current == null || isExpired(current)) {
                    inserted.set(true);
                    return newEntry(encoded, expiresAt);
                }
                return current;
            });
        }
        return inserted.get();
    }

    @Override
    public long increment(String key, long delta, Instant expiresAt) {
        AtomicLong result = new AtomicLong();
        synchronized (capacityLock) {
            ensureCapacity(key);
            entries.compute(key, (ignored, current) -> {
                if (current == null || isExpired(current)) {
                    result.set(delta);
                    return newEntry(encode(delta), expiresAt);
                }
                long updated = decode(current.value(), Long.class) + delta;
                result.set(updated);
                return new Entry(encode(updated), current.revision(), current.expiresAt());
            });
        }
        return result.get();
    }

    @Override
    public boolean expireAt(String key, Instant expiresAt) {
        Entry current = entries.get(key);
        if (current == null || isExpired(current)) {
            if (current != null) {
                entries.remove(key, current);
            }
            return false;
        }
        return entries.replace(key, current, new Entry(current.value(), current.revision(), expiresAt));
    }

    /**
     * 清理过期条目，供后台任务与容量检查使用。
     */
    void purgeExpired() {
        entries.forEach((key, entry) -> {
            if (isExpired(entry)) {
                entries.remove(key, entry);
            }
        });
    }

    /**
     * 返回当前条目数，主要用于测试与监控。
     *
     * @return 当前条目数
     */
    public int size() {
        return entries.size();
    }

    @Override
    public void close() {
        if (cleanupExecutor != null) {
            cleanupExecutor.shutdownNow();
        }
    }

    /** 判断条目是否已过期。 */
    private boolean isExpired(Entry entry) {
        return !clock.instant().isBefore(entry.expiresAt());
    }

    /** 在新增条目时检查容量；调用方必须持有 capacityLock，保证检查与写入原子。 */
    private void ensureCapacity(String key) {
        Entry current = entries.get(key);
        if (current != null && !isExpired(current)) {
            return;
        }
        if (entries.size() >= maxEntries) {
            purgeExpired();
            if (entries.size() >= maxEntries) {
                throw new CacheException("In-memory cache capacity exceeded: " + maxEntries);
            }
        }
    }

    /** 创建带新 revision 的条目。 */
    private Entry newEntry(byte[] value, Instant expiresAt) {
        return new Entry(value, UUID.randomUUID().toString(), expiresAt);
    }

    /** 序列化缓存值。 */
    private byte[] encode(Object value) {
        try {
            return objectMapper.writeValueAsBytes(value);
        } catch (JacksonException e) {
            throw new CacheException("Failed to serialize cache value", e);
        }
    }

    /** 反序列化缓存值。 */
    private <T> T decode(byte[] value, Class<T> type) {
        try {
            return objectMapper.readValue(value, type);
        } catch (JacksonException e) {
            throw new CacheException("Failed to deserialize cache value", e);
        }
    }

    /** 缓存条目。 */
    private record Entry(byte[] value, String revision, Instant expiresAt) {
    }
}
