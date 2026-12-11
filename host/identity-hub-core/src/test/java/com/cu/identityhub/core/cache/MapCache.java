package com.cu.identityhub.core.cache;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 测试用内存缓存：不序列化值，仅用于插件模块的单元/集成测试。
 *
 * @author kewen
 * @since 2026-12-08
 */
public class MapCache implements Cache {

    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();
    private final Clock clock = Clock.systemUTC();

    @Override
    public <T> Optional<CacheEntry<T>> get(String key, Class<T> type) {
        Entry entry = entries.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (expired(entry)) {
            entries.remove(key, entry);
            return Optional.empty();
        }
        return Optional.of(new CacheEntry<>(type.cast(entry.value()), entry.revision()));
    }

    @Override
    public <T> CacheEntry<T> put(String key, T value, Instant expiresAt) {
        Entry entry = new Entry(value, UUID.randomUUID().toString(), expiresAt);
        entries.put(key, entry);
        return new CacheEntry<>(value, entry.revision());
    }

    @Override
    public boolean replace(String key, String expectedRevision, Object value, Instant expiresAt) {
        Entry current = entries.get(key);
        if (current == null || expired(current) || !current.revision().equals(expectedRevision)) {
            return false;
        }
        return entries.replace(key, current,
                new Entry(value, UUID.randomUUID().toString(), expiresAt));
    }

    @Override
    public boolean delete(String key) {
        Entry current = entries.get(key);
        if (current == null) {
            return false;
        }
        if (expired(current)) {
            entries.remove(key, current);
            return false;
        }
        return entries.remove(key, current);
    }

    @Override
    public <T> Optional<T> getAndDelete(String key, Class<T> type) {
        Entry removed = entries.remove(key);
        if (removed == null || expired(removed)) {
            return Optional.empty();
        }
        return Optional.of(type.cast(removed.value()));
    }

    @Override
    public boolean putIfAbsent(String key, Object value, Instant expiresAt) {
        AtomicBoolean inserted = new AtomicBoolean(false);
        entries.compute(key, (ignored, current) -> {
            if (current == null || expired(current)) {
                inserted.set(true);
                return new Entry(value, UUID.randomUUID().toString(), expiresAt);
            }
            return current;
        });
        return inserted.get();
    }

    @Override
    public long increment(String key, long delta, Instant expiresAt) {
        AtomicLong result = new AtomicLong();
        entries.compute(key, (ignored, current) -> {
            if (current == null || expired(current)) {
                result.set(delta);
                return new Entry(delta, UUID.randomUUID().toString(), expiresAt);
            }
            long updated = ((Number) current.value()).longValue() + delta;
            result.set(updated);
            return new Entry(updated, current.revision(), current.expiresAt());
        });
        return result.get();
    }

    @Override
    public boolean expireAt(String key, Instant expiresAt) {
        Entry current = entries.get(key);
        if (current == null || expired(current)) {
            return false;
        }
        return entries.replace(key, current,
                new Entry(current.value(), current.revision(), expiresAt));
    }

    private boolean expired(Entry entry) {
        return !clock.instant().isBefore(entry.expiresAt());
    }

    private record Entry(Object value, String revision, Instant expiresAt) {
    }
}
