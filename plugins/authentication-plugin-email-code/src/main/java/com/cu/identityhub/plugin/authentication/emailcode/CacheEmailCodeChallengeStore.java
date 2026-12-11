package com.cu.identityhub.plugin.authentication.emailcode;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.core.cache.CacheEntry;

import java.time.Instant;
import java.util.Optional;

/**
 * 邮箱验证码挑战的 scoped cache 实现。
 *
 * @author kewen
 * @since 2026-12-08
 */
public class CacheEmailCodeChallengeStore implements EmailCodeChallengeStore {

    /** 插件 scoped cache。 */
    private final Cache cache;

    /**
     * 构造挑战 Store。
     *
     * @param cache 绑定到邮箱验证码插件命名空间的缓存
     */
    public CacheEmailCodeChallengeStore(Cache cache) {
        this.cache = cache;
    }

    @Override
    public void saveOrReplace(EmailCodeChallenge challenge) {
        cache.put(key(challenge.getTraceId()), challenge,
                Instant.ofEpochSecond(challenge.getExpiresAt()));
    }

    @Override
    public Optional<EmailCodeChallenge> findByTraceId(String traceId) {
        return cache.get(key(traceId), EmailCodeChallenge.class).map(CacheEntry::value);
    }

    @Override
    public int incrementAttempts(String traceId, int maxAttempts, long now) {
        for (int attempt = 0; attempt < 3; attempt++) {
            CacheEntry<EmailCodeChallenge> entry = cache.get(key(traceId), EmailCodeChallenge.class)
                    .orElse(null);
            if (entry == null) {
                return 0;
            }
            EmailCodeChallenge challenge = entry.value();
            if (challenge.getConsumedAt() != null || challenge.getExpiresAt() <= now) {
                return 0;
            }
            challenge.setAttempts(challenge.getAttempts() + 1);
            if (challenge.getAttempts() >= maxAttempts) {
                challenge.setConsumedAt(now);
            }
            if (cache.replace(key(traceId), entry.revision(), challenge,
                    Instant.ofEpochSecond(challenge.getExpiresAt()))) {
                return 1;
            }
        }
        return 0;
    }

    @Override
    public int consume(String traceId, long now) {
        for (int attempt = 0; attempt < 3; attempt++) {
            CacheEntry<EmailCodeChallenge> entry = cache.get(key(traceId), EmailCodeChallenge.class)
                    .orElse(null);
            if (entry == null) {
                return 0;
            }
            EmailCodeChallenge challenge = entry.value();
            if (challenge.getConsumedAt() != null || challenge.getExpiresAt() <= now) {
                return 0;
            }
            challenge.setConsumedAt(now);
            if (cache.replace(key(traceId), entry.revision(), challenge,
                    Instant.ofEpochSecond(challenge.getExpiresAt()))) {
                return 1;
            }
        }
        return 0;
    }

    @Override
    public void deleteByTraceId(String traceId) {
        cache.delete(key(traceId));
    }

    private String key(String traceId) {
        return "challenge:" + traceId;
    }
}
