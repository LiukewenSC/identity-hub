package com.cu.identityhub.cache;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.core.cache.CacheException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Redis 缓存实现：使用绝对过期时间、revision CAS 与 Lua 原子操作。
 *
 * <p>流程状态不允许被容量压力淘汰，部署时必须使用 {@code maxmemory-policy noeviction}。
 * Redis 故障按 fail-closed 处理，不自动降级到内存实现。</p>
 *
 * @author kewen
 * @since 2026-12-08
 */
public class RedisCache implements Cache {

    /** 损坏缓存值诊断日志；只记录异常类型，不记录缓存值或完整 key。 */
    private static final Logger log = LoggerFactory.getLogger(RedisCache.class);

    /** 仅当 revision 匹配时替换。 */
    private static final RedisScript<Long> REPLACE_SCRIPT = redisScript("""
            local current = redis.call('GET', KEYS[1])
            if not current then
              return 0
            end
            local ok, obj = pcall(cjson.decode, current)
            if not ok or obj.revision ~= ARGV[1] then
              return 0
            end
            redis.call('SET', KEYS[1], ARGV[2], 'PX', ARGV[3])
            return 1
            """, Long.class);

    /** 原子读取并删除。 */
    private static final RedisScript<String> GET_AND_DELETE_SCRIPT = redisScript("""
            local current = redis.call('GET', KEYS[1])
            if current then
              redis.call('DEL', KEYS[1])
            end
            return current
            """, String.class);

    /** 原子累加，首次写入设置过期时间。 */
    private static final RedisScript<Long> INCREMENT_SCRIPT = redisScript("""
            local current = redis.call('GET', KEYS[1])
            local value = redis.call('INCRBY', KEYS[1], ARGV[1])
            if not current then
              redis.call('PEXPIRE', KEYS[1], ARGV[2])
            end
            return value
            """, Long.class);

    /** Redis 模板。 */
    private final StringRedisTemplate template;

    /** JSON 序列化器。 */
    private final ObjectMapper objectMapper;

    /** 当前时钟。 */
    private final Clock clock;

    /**
     * 使用系统时钟构造 Redis 缓存。
     *
     * @param template Redis 模板
     * @param objectMapper JSON 序列化器
     */
    public RedisCache(StringRedisTemplate template, ObjectMapper objectMapper) {
        this(template, objectMapper, Clock.systemUTC());
    }

    /**
     * 使用指定时钟构造 Redis 缓存，便于测试。
     *
     * @param template Redis 模板
     * @param objectMapper JSON 序列化器
     * @param clock 时钟
     */
    RedisCache(StringRedisTemplate template, ObjectMapper objectMapper, Clock clock) {
        this.template = template;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    public <T> Optional<CacheEntry<T>> get(String key, Class<T> type) {
        String raw = withRedis("get", () -> template.opsForValue().get(key));
        if (raw == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(decode(raw, type));
        } catch (CacheException e) {
            // 损坏的值按 miss 处理并删除，避免持续阻断同一 key。
            log.warn("Corrupted cache value treated as miss: operation=get, exception={}",
                    e.getClass().getSimpleName());
            withRedis("delete-corrupted", () -> template.delete(key));
            return Optional.empty();
        }
    }

    @Override
    public <T> CacheEntry<T> put(String key, T value, Instant expiresAt) {
        String revision = UUID.randomUUID().toString();
        String envelope = encode(value, revision);
        Duration ttl = Duration.ofMillis(ttlMillis(expiresAt));
        withRedis("put", () -> {
            template.opsForValue().set(key, envelope, ttl);
            return null;
        });
        return new CacheEntry<>(value, revision);
    }

    @Override
    public boolean replace(String key, String expectedRevision, Object value, Instant expiresAt) {
        String revision = UUID.randomUUID().toString();
        String envelope = encode(value, revision);
        Long result = withRedis("replace", () -> template.execute(
                REPLACE_SCRIPT,
                List.of(key),
                expectedRevision,
                envelope,
                String.valueOf(ttlMillis(expiresAt))));
        return result != null && result == 1L;
    }

    @Override
    public boolean delete(String key) {
        return Boolean.TRUE.equals(withRedis("delete", () -> template.delete(key)));
    }

    @Override
    public <T> Optional<T> getAndDelete(String key, Class<T> type) {
        String raw = withRedis("get-and-delete", () -> template.execute(
                GET_AND_DELETE_SCRIPT, List.of(key)));
        if (raw == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(decode(raw, type).value());
        } catch (CacheException e) {
            log.warn("Corrupted cache value treated as miss: operation=get-and-delete, exception={}",
                    e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    @Override
    public boolean putIfAbsent(String key, Object value, Instant expiresAt) {
        String revision = UUID.randomUUID().toString();
        String envelope = encode(value, revision);
        Duration ttl = Duration.ofMillis(ttlMillis(expiresAt));
        return Boolean.TRUE.equals(withRedis("put-if-absent",
                () -> template.opsForValue().setIfAbsent(key, envelope, ttl)));
    }

    @Override
    public long increment(String key, long delta, Instant expiresAt) {
        Long result = withRedis("increment", () -> template.execute(
                INCREMENT_SCRIPT,
                List.of(key),
                String.valueOf(delta),
                String.valueOf(ttlMillis(expiresAt))));
        return result == null ? 0L : result;
    }

    @Override
    public boolean expireAt(String key, Instant expiresAt) {
        if (!expiresAt.isAfter(clock.instant())) {
            return delete(key);
        }
        return Boolean.TRUE.equals(withRedis("expire-at", () -> template.expireAt(key, expiresAt)));
    }

    /** 计算剩余 TTL，至少 1 毫秒。 */
    private long ttlMillis(Instant expiresAt) {
        long millis = Duration.between(clock.instant(), expiresAt).toMillis();
        return Math.max(1L, millis);
    }

    /** 编码信封，避免把任意值直接作为 JSON 顶层结构。 */
    private String encode(Object value, String revision) {
        try {
            String payload = objectMapper.writeValueAsString(value);
            return objectMapper.writeValueAsString(new Envelope(revision, payload));
        } catch (JacksonException e) {
            throw new CacheException("Failed to serialize cache value", e);
        }
    }

    /** 解码信封；纯数字计数器没有信封，按目标类型直接解析。 */
    private <T> CacheEntry<T> decode(String raw, Class<T> type) {
        try {
            Envelope envelope = objectMapper.readValue(raw, Envelope.class);
            return new CacheEntry<>(objectMapper.readValue(envelope.payload(), type), envelope.revision());
        } catch (JacksonException envelopeError) {
            try {
                return new CacheEntry<>(objectMapper.readValue(raw, type), "");
            } catch (JacksonException valueError) {
                throw new CacheException("Failed to deserialize cache value", valueError);
            }
        }
    }

    /** 执行 Redis 操作并把运行时异常归一为 CacheException。 */
    private <T> T withRedis(String operation, Supplier<T> action) {
        try {
            return action.get();
        } catch (CacheException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new CacheException("Redis cache " + operation + " failed", e);
        }
    }

    /** 创建带结果类型的 Redis 脚本。 */
    private static <T> RedisScript<T> redisScript(String text, Class<T> resultType) {
        DefaultRedisScript<T> script = new DefaultRedisScript<>();
        script.setScriptText(text);
        script.setResultType(resultType);
        return script;
    }

    /** 缓存信封：revision + 序列化后的 payload。 */
    private record Envelope(String revision, String payload) {
    }
}
