package com.cu.identityhub.plugin.authentication.emailcode;

import com.cu.identityhub.core.cache.MapCache;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 邮箱验证码挑战 scoped cache 实现测试。
 *
 * @author kewen
 * @since 2026-12-08
 */
class CacheEmailCodeChallengeStoreTest {

    private final CacheEmailCodeChallengeStore store =
            new CacheEmailCodeChallengeStore(new MapCache());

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
}
