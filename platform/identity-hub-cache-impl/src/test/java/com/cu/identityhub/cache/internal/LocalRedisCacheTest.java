package com.cu.identityhub.cache.internal;

import com.cu.identityhub.cache.PrefixedCache;
import com.cu.identityhub.cache.Cache;
import com.cu.identityhub.cache.CacheKeyHasher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 本地 Redis 契约测试：本机 6379 可用时运行，使用随机前缀隔离测试数据。
 *
 * @author kewen
 * @since 2026-12-08
 */
@EnabledIf("localRedisAvailable")
class LocalRedisCacheTest extends CacheContractTest {

    /** 当前测试使用的连接工厂。 */
    private LettuceConnectionFactory connectionFactory;

    /** 每个测试使用独立的 Redis 前缀。 */
    private String prefix;

    static boolean localRedisAvailable() {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("localhost", 6379), 200);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    @Override
    protected Cache createCache() {
        prefix = "identity-hub-test:" + UUID.randomUUID() + ":";
        return new PrefixedCache(rawCache(), prefix);
    }

    @Test
    void twoRedisInstancesShareState() {
        String sharedPrefix = "identity-hub-test:" + UUID.randomUUID() + ":";
        StringRedisTemplate template = new StringRedisTemplate(connectionFactory);
        template.afterPropertiesSet();
        ObjectMapper objectMapper = new ObjectMapper();
        Cache first = new PrefixedCache(new RedisCache(template, objectMapper), sharedPrefix);
        Cache second = new PrefixedCache(new RedisCache(template, objectMapper), sharedPrefix);

        first.put("shared", "value", Instant.now().plusSeconds(30));

        assertThat(second.get("shared", String.class).map(entry -> entry.value())).contains("value");
    }

    @Test
    void sensitiveValuesDoNotAppearInRedisKeys() {
        CacheKeyHasher hasher = new CacheKeyHasher("test-secret");
        List<String> rawValues = List.of("CO_sensitive-code", "AT_sensitive-token",
                "sensitive-state", "user@example.com", "13800000001");
        for (String value : rawValues) {
            cache().put("sha:" + hasher.sha256(value), "value", Instant.now().plusSeconds(30));
            cache().put("hmac:" + hasher.hmacSha256(value), "value", Instant.now().plusSeconds(30));
        }

        StringRedisTemplate template = new StringRedisTemplate(connectionFactory);
        template.afterPropertiesSet();
        Set<String> keys = template.keys(prefix + "*");

        assertThat(keys).isNotNull();
        for (String value : rawValues) {
            assertThat(keys).noneMatch(key -> key.contains(value));
        }
    }

    @AfterEach
    void closeConnectionFactory() {
        if (connectionFactory != null) {
            connectionFactory.destroy();
            connectionFactory = null;
        }
    }

    private Cache rawCache() {
        RedisStandaloneConfiguration configuration = new RedisStandaloneConfiguration("localhost", 6379);
        connectionFactory = new LettuceConnectionFactory(configuration);
        connectionFactory.afterPropertiesSet();
        StringRedisTemplate template = new StringRedisTemplate(connectionFactory);
        template.afterPropertiesSet();
        return new RedisCache(template, new ObjectMapper());
    }
}
