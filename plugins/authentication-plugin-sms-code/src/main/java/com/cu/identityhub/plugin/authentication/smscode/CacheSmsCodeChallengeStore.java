package com.cu.identityhub.plugin.authentication.smscode;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.core.cache.CacheEntry;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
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

    /** 插件 scoped cache。 */
    private final Cache cache;

    /**
     * 构造挑战 Store。
     *
     * @param cache 绑定到短信验证码插件命名空间的缓存
     */
    public CacheSmsCodeChallengeStore(Cache cache) {
        this.cache = cache;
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

    private String challengeKey(String traceId) {
        return "challenge:" + traceId;
    }

    private String lastSentKey(String phone) {
        return "last-sent:phone:" + hash(phone);
    }

    private String phoneDailyKey(String instanceId, String phone, long since) {
        return "daily:phone:" + instanceId + ":" + hash(phone) + ":" + date(since);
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

    private String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
