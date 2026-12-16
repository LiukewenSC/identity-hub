package com.cu.identityhub.plugin.authentication.emailcode;

import com.cu.identityhub.core.cache.CacheKeyHasher;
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

    /** 目的地失败窗口时长（秒）：自首次失败起固定 1 小时，不随后续失败续命。 */
    private static final long FAILURE_WINDOW_TTL_SECONDS = 3600L;

    /** 插件 scoped cache。 */
    private final Cache cache;

    /** 目的地进入缓存键前的 HMAC 摘要工具；邮箱是 PII，禁止裸值或无盐哈希进键。 */
    private final CacheKeyHasher keyHasher;

    /**
     * 构造挑战 Store。
     *
     * @param cache 绑定到邮箱验证码插件命名空间的缓存
     * @param keyHasher 目的地 HMAC 键材料工具，密钥来自宿主缓存配置
     */
    public CacheEmailCodeChallengeStore(Cache cache, CacheKeyHasher keyHasher) {
        this.cache = cache;
        this.keyHasher = keyHasher;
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

    @Override
    public long failureCountByEmail(String email) {
        return cache.get(failureWindowKey(email), Long.class)
                .map(CacheEntry::value)
                .orElse(0L);
    }

    @Override
    public long incrementFailuresByEmail(String email, long now) {
        // 缓存 increment 在键已存在时保留原过期时间，因此窗口从首次失败起固定 1 小时，
        // 后续失败不会把窗口无限续命，合法用户最迟 1 小时后即可重新校验。
        return cache.increment(failureWindowKey(email), 1,
                Instant.ofEpochSecond(now + FAILURE_WINDOW_TTL_SECONDS));
    }

    @Override
    public void clearFailuresByEmail(String email) {
        cache.delete(failureWindowKey(email));
    }

    private String key(String traceId) {
        return "challenge:" + traceId;
    }

    private String failureWindowKey(String email) {
        return "failure-window:email:" + keyHasher.hmacSha256(email);
    }
}
