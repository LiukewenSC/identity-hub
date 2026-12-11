package com.cu.identityhub.cache;

import com.cu.identityhub.core.cache.CacheException;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Redis 故障时 fail-closed，不静默降级。
 *
 * @author kewen
 * @since 2026-12-08
 */
class RedisCacheFailClosedTest {

    @Test
    void getFailureIsWrappedAsCacheException() {
        RedisCache cache = cacheWithFailingGet();

        assertThatThrownBy(() -> cache.get("key", String.class))
                .isInstanceOf(CacheException.class)
                .hasMessageContaining("get");
    }

    @Test
    void putFailureIsWrappedAsCacheException() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> operations = mock(ValueOperations.class);
        when(template.opsForValue()).thenReturn(operations);
        doThrow(new RedisConnectionFailureException("down"))
                .when(operations).set(eq("key"), anyString(), any(Duration.class));

        RedisCache cache = new RedisCache(template, new ObjectMapper());

        assertThatThrownBy(() -> cache.put("key", "value", Instant.now().plusSeconds(30)))
                .isInstanceOf(CacheException.class)
                .hasMessageContaining("put");
    }

    private RedisCache cacheWithFailingGet() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> operations = mock(ValueOperations.class);
        when(template.opsForValue()).thenReturn(operations);
        when(operations.get("key")).thenThrow(new RedisConnectionFailureException("down"));
        return new RedisCache(template, new ObjectMapper());
    }
}
