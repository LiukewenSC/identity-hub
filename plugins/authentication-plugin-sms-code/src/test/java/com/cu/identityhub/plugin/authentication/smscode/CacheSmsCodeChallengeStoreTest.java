package com.cu.identityhub.plugin.authentication.smscode;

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
 * 短信验证码挑战 scoped cache 实现测试。
 *
 * @author kewen
 * @since 2026-12-08
 */
class CacheSmsCodeChallengeStoreTest {

    /** 目的地 HMAC 密钥工具：与自动装配注入的宿主配置同型。 */
    private final CacheKeyHasher keyHasher = new CacheKeyHasher("test-secret");

    /** 记录实际业务 key 的缓存，用于断言手机号不以裸值或无盐哈希进键。 */
    private final RecordingCache cache = new RecordingCache();

    private final CacheSmsCodeChallengeStore store =
            new CacheSmsCodeChallengeStore(cache, keyHasher);

    @Test
    void savesAndConsumesChallengeOnce() {
        long now = Instant.now().getEpochSecond();
        store.saveOrReplace(challenge("trace-1", now + 60));

        assertThat(store.findByTraceId("trace-1")).isPresent();
        assertThat(store.consume("trace-1", now)).isEqualTo(1);
        assertThat(store.consume("trace-1", now)).isZero();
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
    void recordsSendCountersAndLastSentAt() {
        long now = Instant.now().getEpochSecond();
        String phone = "13800000001";
        store.recordSend("sms", phone, now);
        store.recordSend("sms", phone, now);

        assertThat(store.latestSentAtByPhone(phone)).isEqualTo(now);
        assertThat(store.countByPhoneSince("sms", phone, now)).isEqualTo(2);
        assertThat(store.countSince("sms", now)).isEqualTo(2);
    }

    @Test
    void destinationFailureWindowIncrementsCountsAndClears() {
        long now = Instant.now().getEpochSecond();

        assertThat(store.failureCountByPhone("13800000001")).isZero();
        assertThat(store.incrementFailuresByPhone("13800000001", now)).isEqualTo(1);
        assertThat(store.incrementFailuresByPhone("13800000001", now)).isEqualTo(2);
        assertThat(store.failureCountByPhone("13800000001")).isEqualTo(2);
        assertThat(store.failureCountByPhone("13800000002")).isZero();

        store.clearFailuresByPhone("13800000001");

        assertThat(store.failureCountByPhone("13800000001")).isZero();
    }

    @Test
    void destinationCacheKeysUseHmacAndNeverContainRawPhone() {
        long now = Instant.now().getEpochSecond();
        String phone = "13800000001";
        String hmac = keyHasher.hmacSha256(phone);

        store.recordSend("sms", phone, now);
        store.latestSentAtByPhone(phone);
        store.countByPhoneSince("sms", phone, now);
        store.incrementFailuresByPhone(phone, now);

        assertThat(cache.keys).allMatch(key -> !key.contains(phone));
        assertThat(cache.keys).anyMatch(key -> key.equals("last-sent:phone:" + hmac));
        assertThat(cache.keys).anyMatch(key -> key.startsWith("daily:phone:sms:" + hmac + ":"));
        assertThat(cache.keys).anyMatch(key -> key.equals("failure-window:phone:" + hmac));
    }

    @Test
    void expiredChallengeIsTreatedAsMissing() {
        store.saveOrReplace(challenge("trace-3", Instant.now().minusSeconds(1).getEpochSecond()));

        assertThat(store.findByTraceId("trace-3")).isEmpty();
        assertThat(store.consume("trace-3", Instant.now().getEpochSecond())).isZero();
    }

    private SmsCodeChallenge challenge(String traceId, long expiresAt) {
        SmsCodeChallenge challenge = new SmsCodeChallenge();
        challenge.setTraceId(traceId);
        challenge.setAuthenticationPluginInstanceId("sms");
        challenge.setPhone("13800000001");
        challenge.setCodeSalt("salt");
        challenge.setCodeHash("hash");
        challenge.setAttempts(0);
        challenge.setCreatedAt(Instant.now().getEpochSecond());
        challenge.setExpiresAt(expiresAt);
        challenge.setLastSentAt(Instant.now().getEpochSecond());
        return challenge;
    }

    /** 仅记录业务 key 的 MapCache 包装，用于断言键材料不含手机号裸值。 */
    private static final class RecordingCache extends MapCache {

        /** 依次访问过的业务 key。 */
        private final List<String> keys = new ArrayList<>();

        @Override
        public <T> Optional<CacheEntry<T>> get(String key, Class<T> type) {
            keys.add(key);
            return super.get(key, type);
        }

        @Override
        public <T> CacheEntry<T> put(String key, T value, Instant expiresAt) {
            keys.add(key);
            return super.put(key, value, expiresAt);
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
