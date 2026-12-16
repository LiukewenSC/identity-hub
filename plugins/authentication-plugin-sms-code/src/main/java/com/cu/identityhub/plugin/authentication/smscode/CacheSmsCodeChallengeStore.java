package com.cu.identityhub.plugin.authentication.smscode;

import com.cu.identityhub.core.cache.CacheKeyHasher;
import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.core.cache.CacheEntry;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * 短信验证码挑战的 scoped cache 实现：challenge 按 traceId 存，
 * 手机号/实例限流使用独立计数器 key。
 *
 * @author kewen
 * @since 2026-12-08
 */
public class CacheSmsCodeChallengeStore implements SmsCodeChallengeStore {

    /** 一天秒数。 */
    private static final long SECONDS_PER_DAY = 86400L;

    /** 日期格式。 */
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.BASIC_ISO_DATE;

    /** 目的地失败窗口时长（秒）：自首次失败起固定 1 小时，不随后续失败续命。 */
    private static final long FAILURE_WINDOW_TTL_SECONDS = 3600L;

    /** 插件 scoped cache。 */
    private final Cache cache;

    /** 目的地进入缓存键前的 HMAC 摘要工具；手机号是 PII，禁止裸值或无盐哈希进键。 */
    private final CacheKeyHasher keyHasher;

    /**
     * 构造挑战 Store。
     *
     * @param cache 绑定到短信验证码插件命名空间的缓存
     * @param keyHasher 目的地 HMAC 键材料工具，密钥来自宿主缓存配置
     */
    public CacheSmsCodeChallengeStore(Cache cache, CacheKeyHasher keyHasher) {
        this.cache = cache;
        this.keyHasher = keyHasher;
    }

    @Override
    public void saveOrReplace(SmsCodeChallenge challenge) {
        cache.put(challengeKey(challenge.getTraceId()), challenge,
                Instant.ofEpochSecond(challenge.getExpiresAt()));
    }

    @Override
    public Optional<SmsCodeChallenge> findByTraceId(String traceId) {
        return cache.get(challengeKey(traceId), SmsCodeChallenge.class).map(CacheEntry::value);
    }

    @Override
    public int incrementAttempts(String traceId, int maxAttempts, long now) {
        for (int attempt = 0; attempt < 3; attempt++) {
            CacheEntry<SmsCodeChallenge> entry = cache.get(challengeKey(traceId), SmsCodeChallenge.class)
                    .orElse(null);
            if (entry == null) {
                return 0;
            }
            SmsCodeChallenge challenge = entry.value();
            if (challenge.getConsumedAt() != null || challenge.getExpiresAt() <= now) {
                return 0;
            }
            challenge.setAttempts(challenge.getAttempts() + 1);
            if (challenge.getAttempts() >= maxAttempts) {
                challenge.setConsumedAt(now);
            }
            if (cache.replace(challengeKey(traceId), entry.revision(), challenge,
                    Instant.ofEpochSecond(challenge.getExpiresAt()))) {
                return 1;
            }
        }
        return 0;
    }

    @Override
    public int consume(String traceId, long now) {
        for (int attempt = 0; attempt < 3; attempt++) {
            CacheEntry<SmsCodeChallenge> entry = cache.get(challengeKey(traceId), SmsCodeChallenge.class)
                    .orElse(null);
            if (entry == null) {
                return 0;
            }
            SmsCodeChallenge challenge = entry.value();
            if (challenge.getConsumedAt() != null || challenge.getExpiresAt() <= now) {
                return 0;
            }
            challenge.setConsumedAt(now);
            if (cache.replace(challengeKey(traceId), entry.revision(), challenge,
                    Instant.ofEpochSecond(challenge.getExpiresAt()))) {
                return 1;
            }
        }
        return 0;
    }

    @Override
    public void deleteByTraceId(String traceId) {
        cache.delete(challengeKey(traceId));
    }

    @Override
    public long latestSentAtByPhone(String phone) {
        return cache.get(lastSentKey(phone), Long.class)
                .map(CacheEntry::value)
                .orElse(0L);
    }

    @Override
    public long countByPhoneSince(String authenticationPluginInstanceId, String phone, long since) {
        return cache.get(phoneDailyKey(authenticationPluginInstanceId, phone, since), Long.class)
                .map(CacheEntry::value)
                .orElse(0L);
    }

    @Override
    public long countSince(String authenticationPluginInstanceId, long since) {
        return cache.get(instanceDailyKey(authenticationPluginInstanceId, since), Long.class)
                .map(CacheEntry::value)
                .orElse(0L);
    }

    @Override
    public void recordSend(String authenticationPluginInstanceId, String phone, long now) {
        Instant nextDay = nextDay(now);
        cache.increment(phoneDailyKey(authenticationPluginInstanceId, phone, now), 1, nextDay);
        cache.increment(instanceDailyKey(authenticationPluginInstanceId, now), 1, nextDay);
        cache.put(lastSentKey(phone), now, Instant.ofEpochSecond(now + SECONDS_PER_DAY));
    }

    @Override
    public long failureCountByPhone(String phone) {
        return cache.get(failureWindowKey(phone), Long.class)
                .map(CacheEntry::value)
                .orElse(0L);
    }

    @Override
    public long incrementFailuresByPhone(String phone, long now) {
        // 缓存 increment 在键已存在时保留原过期时间，因此窗口从首次失败起固定 1 小时，
        // 后续失败不会把窗口无限续命，合法用户最迟 1 小时后即可重新校验。
        return cache.increment(failureWindowKey(phone), 1,
                Instant.ofEpochSecond(now + FAILURE_WINDOW_TTL_SECONDS));
    }

    @Override
    public void clearFailuresByPhone(String phone) {
        cache.delete(failureWindowKey(phone));
    }

    private String challengeKey(String traceId) {
        return "challenge:" + traceId;
    }

    private String lastSentKey(String phone) {
        return "last-sent:phone:" + keyHasher.hmacSha256(phone);
    }

    private String phoneDailyKey(String instanceId, String phone, long since) {
        return "daily:phone:" + instanceId + ":" + keyHasher.hmacSha256(phone) + ":" + date(since);
    }

    private String failureWindowKey(String phone) {
        return "failure-window:phone:" + keyHasher.hmacSha256(phone);
    }

    private String instanceDailyKey(String instanceId, long since) {
        return "daily:instance:" + instanceId + ":" + date(since);
    }

    private String date(long epochSecond) {
        return LocalDate.ofInstant(Instant.ofEpochSecond(epochSecond), ZoneOffset.UTC)
                .format(DATE_FORMAT);
    }

    private Instant nextDay(long epochSecond) {
        return LocalDate.ofInstant(Instant.ofEpochSecond(epochSecond), ZoneOffset.UTC)
                .plusDays(1)
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant();
    }
}
