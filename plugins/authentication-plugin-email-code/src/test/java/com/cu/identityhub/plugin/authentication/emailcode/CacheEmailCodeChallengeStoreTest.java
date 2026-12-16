package com.cu.identityhub.plugin.authentication.emailcode;

import com.cu.identityhub.core.cache.CacheKeyHasher;
import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.core.cache.MapCache;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 邮箱验证码挑战 scoped cache 实现测试。
 *
 * @author kewen
 * @since 2026-12-08
 */
class CacheEmailCodeChallengeStoreTest {

    /** 目的地 HMAC 密钥工具：与自动装配注入的宿主配置同型。 */
    private final CacheKeyHasher keyHasher = new CacheKeyHasher("test-secret");

    /** 记录实际业务 key 的缓存，用于断言目的地不以裸值进键。 */
    private final RecordingCache cache = new RecordingCache();

    private final CacheEmailCodeChallengeStore store =
            new CacheEmailCodeChallengeStore(cache, keyHasher);

    @Test
    void savesAndConsumesChallengeOnce() {
        store.saveOrReplace(challenge("trace-1", Instant.now().plusSeconds(60).getEpochSecond()));

        assertThat(store.findByTraceId("trace-1")).isPresent();
        assertThat(store.consume("trace-1", Instant.now().getEpochSecond())).isEqualTo(1);
        assertThat(store.consume("trace-1", Instant.now().getEpochSecond())).isZero();
    }

    @Test
    void incrementsAttemptsAndConsumesAtLimit() {
        long now = Instant.now().getEpochSecond();
        store.saveOrReplace(challenge("trace-2", now + 60));

        assertThat(store.incrementAttempts("trace-2", 2, now)).isEqualTo(1);
        assertThat(store.incrementAttempts("trace-2", 2, now)).isEqualTo(1);
        assertThat(store.findByTraceId("trace-2").orElseThrow().getConsumedAt()).isNotNull();
        assertThat(store.consume("trace-2", now)).isZero();
    }

    @Test
    void destinationFailureWindowIncrementsCountsAndClears() {
        long now = Instant.now().getEpochSecond();

        assertThat(store.failureCountByEmail("user@example.com")).isZero();
        assertThat(store.incrementFailuresByEmail("user@example.com", now)).isEqualTo(1);
        assertThat(store.incrementFailuresByEmail("user@example.com", now)).isEqualTo(2);
        assertThat(store.failureCountByEmail("user@example.com")).isEqualTo(2);
        assertThat(store.failureCountByEmail("other@example.com")).isZero();

        store.clearFailuresByEmail("user@example.com");

        assertThat(store.failureCountByEmail("user@example.com")).isZero();
    }

    @Test
    void destinationCacheKeyUsesHmacAndNeverContainsRawEmail() {
        long now = Instant.now().getEpochSecond();
        store.incrementFailuresByEmail("user@example.com", now);
        store.failureCountByEmail("user@example.com");

        assertThat(cache.keys).allMatch(key -> !key.contains("user@example.com"));
        assertThat(cache.keys).contains(
                "failure-window:email:" + keyHasher.hmacSha256("user@example.com"));
    }

    @Test
    void expiredChallengeIsTreatedAsMissing() {
        store.saveOrReplace(challenge("trace-3", Instant.now().minusSeconds(1).getEpochSecond()));

        assertThat(store.findByTraceId("trace-3")).isEmpty();
        assertThat(store.consume("trace-3", Instant.now().getEpochSecond())).isZero();
    }

    private EmailCodeChallenge challenge(String traceId, long expiresAt) {
        EmailCodeChallenge challenge = new EmailCodeChallenge();
        challenge.setTraceId(traceId);
        challenge.setEmail("user@example.com");
        challenge.setCodeSalt("salt");
        challenge.setCodeHash("hash");
        challenge.setAttempts(0);
        challenge.setCreatedAt(Instant.now().getEpochSecond());
        challenge.setExpiresAt(expiresAt);
        challenge.setLastSentAt(Instant.now().getEpochSecond());
        return challenge;
    }

    /** 仅记录业务 key 的 MapCache 包装，用于断言键材料不含目的地裸值。 */
    private static final class RecordingCache extends MapCache {

        /** 依次访问过的业务 key。 */
        private final List<String> keys = new ArrayList<>();

        @Override
        public <T> Optional<CacheEntry<T>> get(String key, Class<T> type) {
            keys.add(key);
            return super.get(key, type);
        }

        @Override
        public long increment(String key, long delta, Instant expiresAt) {
            keys.add(key);
            return super.increment(key, delta, expiresAt);
        }

        @Override
        public boolean delete(String key) {
            keys.add(key);
            return super.delete(key);
        }
    }
}
