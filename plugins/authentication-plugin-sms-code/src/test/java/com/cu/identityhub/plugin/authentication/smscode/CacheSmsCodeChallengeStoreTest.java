package com.cu.identityhub.plugin.authentication.smscode;

import com.cu.identityhub.core.cache.MapCache;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 短信验证码挑战 scoped cache 实现测试。
 *
 * @author kewen
 * @since 2026-12-08
 */
class CacheSmsCodeChallengeStoreTest {

    private final CacheSmsCodeChallengeStore store =
            new CacheSmsCodeChallengeStore(new MapCache());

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
}
