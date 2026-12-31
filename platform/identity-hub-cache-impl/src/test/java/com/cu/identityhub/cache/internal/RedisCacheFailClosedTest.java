package com.cu.identityhub.cache.internal;

import com.cu.identityhub.cache.CacheException;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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

    @Test
    void corruptedGetThrowsAndDoesNotDeleteKey() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> operations = mock(ValueOperations.class);
        when(template.opsForValue()).thenReturn(operations);
        when(operations.get("key")).thenReturn("{not-json");

        RedisCache cache = new RedisCache(template, new ObjectMapper());

        assertThatThrownBy(() -> cache.get("key", String.class))
                .isInstanceOf(CacheException.class);
        // 无条件删 key 会误删并发写入的新值，故损坏路径绝不调用 delete。
        verify(template, never()).delete(anyString());
    }

    @Test
    void corruptedGetDoesNotDeleteConcurrentlyOverwrittenValue() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> operations = mock(ValueOperations.class);
        when(template.opsForValue()).thenReturn(operations);
        // 第一次读到损坏旧值期间，另一方已把同一 key 覆盖为合法新值。
        String validEnvelope = "{\"revision\":\"r-1\",\"payload\":\"\\\"new-value\\\"\"}";
        when(operations.get("key")).thenReturn("{not-json", validEnvelope);

        RedisCache cache = new RedisCache(template, new ObjectMapper());

        assertThatThrownBy(() -> cache.get("key", String.class))
                .isInstanceOf(CacheException.class);
        assertThat(cache.get("key", String.class).orElseThrow().value()).isEqualTo("new-value");
        assertThat(cache.get("key", String.class).orElseThrow().revision()).isEqualTo("r-1");
        verify(template, never()).delete(anyString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void corruptedGetAndDeleteThrowsInsteadOfReturningEmpty() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        doReturn("{not-json").when(template)
                .execute(any(RedisScript.class), eq(List.of("key")));

        RedisCache cache = new RedisCache(template, new ObjectMapper());

        assertThatThrownBy(() -> cache.getAndDelete("key", String.class))
                .isInstanceOf(CacheException.class);
        verify(template, never()).delete(anyString());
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
