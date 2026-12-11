package com.cu.identityhub.cache;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.core.cache.CacheEntry;

import java.time.Instant;
import java.util.Optional;

/**
 * 绑定命名空间前缀的缓存视图：调用方只传业务 key。
 *
 * @author kewen
 * @since 2026-12-08
 */
public final class PrefixedCache implements Cache {

    /** 业务 key 最大长度。 */
    private static final int MAX_BUSINESS_KEY_LENGTH = 200;

    /** 最终 key 最大长度。 */
    private static final int MAX_FULL_KEY_LENGTH = 512;

    /** 底层缓存。 */
    private final Cache delegate;

    /** 已规范化的前缀，始终以冒号结尾。 */
    private final String prefix;

    /**
     * 构造绑定前缀的缓存视图。
     *
     * @param delegate 底层缓存
     * @param prefix 命名空间前缀
     * @throws IllegalArgumentException delegate 为空或 prefix 空白时抛出
     */
    public PrefixedCache(Cache delegate, String prefix) {
        if (delegate == null) {
            throw new IllegalArgumentException("Cache delegate must not be null");
        }
        if (prefix == null || prefix.isBlank()) {
            throw new IllegalArgumentException("Cache key prefix must not be blank");
        }
        String trimmed = prefix.trim();
        this.delegate = delegate;
        this.prefix = trimmed.endsWith(":") ? trimmed : trimmed + ":";
    }

    @Override
    public <T> Optional<CacheEntry<T>> get(String key, Class<T> type) {
        return delegate.get(fullKey(key), type);
    }

    @Override
    public <T> CacheEntry<T> put(String key, T value, Instant expiresAt) {
        return delegate.put(fullKey(key), value, expiresAt);
    }

    @Override
    public boolean replace(String key, String expectedRevision, Object value, Instant expiresAt) {
        return delegate.replace(fullKey(key), expectedRevision, value, expiresAt);
    }

    @Override
    public boolean delete(String key) {
        return delegate.delete(fullKey(key));
    }

    @Override
    public <T> Optional<T> getAndDelete(String key, Class<T> type) {
        return delegate.getAndDelete(fullKey(key), type);
    }

    @Override
    public boolean putIfAbsent(String key, Object value, Instant expiresAt) {
        return delegate.putIfAbsent(fullKey(key), value, expiresAt);
    }

    @Override
    public long increment(String key, long delta, Instant expiresAt) {
        return delegate.increment(fullKey(key), delta, expiresAt);
    }

    @Override
    public boolean expireAt(String key, Instant expiresAt) {
        return delegate.expireAt(fullKey(key), expiresAt);
    }

    /** 校验业务 key 并拼接完整 key。 */
    private String fullKey(String businessKey) {
        if (businessKey == null || businessKey.isBlank()) {
            throw new IllegalArgumentException("Cache business key must not be blank");
        }
        if (businessKey.length() > MAX_BUSINESS_KEY_LENGTH) {
            throw new IllegalArgumentException("Cache business key is too long");
        }
        if (businessKey.startsWith(":") || businessKey.contains("::")) {
            throw new IllegalArgumentException("Cache business key contains an empty segment");
        }
        if (businessKey.chars().anyMatch(codePoint -> Character.isISOControl(codePoint)
                || Character.isWhitespace(codePoint))) {
            throw new IllegalArgumentException("Cache business key contains invalid characters");
        }
        String fullKey = prefix + businessKey;
        if (fullKey.length() > MAX_FULL_KEY_LENGTH) {
            throw new IllegalArgumentException("Cache key is too long");
        }
        return fullKey;
    }
}
