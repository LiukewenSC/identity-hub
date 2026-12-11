package com.cu.identityhub.cache;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.core.cache.CacheException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.env.MockEnvironment;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 缓存 provider 装配与配置校验测试。
 *
 * @author kewen
 * @since 2026-12-08
 */
class CacheConfigurationTest {

    private final CacheConfiguration configuration = new CacheConfiguration();

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void memoryProviderCreatesMemoryCache() {
        CacheProperties properties = new CacheProperties();
        properties.setProvider(CacheProvider.MEMORY);
        properties.getMemory().setMaxEntries(1);

        Cache cache = configuration.cache(properties, environment(false),
                objectMapper, mockProvider());

        assertThat(cache).isInstanceOf(InMemoryCache.class);
        cache.put("one", "value", Instant.now().plusSeconds(30));
        assertThatThrownBy(() -> cache.put("two", "value", Instant.now().plusSeconds(30)))
                .isInstanceOf(CacheException.class);
    }

    @Test
    void redisProviderCreatesRedisCache() {
        CacheProperties properties = new CacheProperties();
        properties.setProvider(CacheProvider.REDIS);
        StringRedisTemplate template = mock(StringRedisTemplate.class);

        Cache cache = configuration.cache(properties, environment(false),
                objectMapper, providerOf(template));

        assertThat(cache).isInstanceOf(RedisCache.class);
    }

    @Test
    void productionProfileRejectsMemoryProvider() {
        CacheProperties properties = new CacheProperties();
        properties.setProvider(CacheProvider.MEMORY);

        assertThatThrownBy(() -> configuration.cache(properties, environment(true),
                objectMapper, mockProvider()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("redis");
    }

    @Test
    void missingProviderIsRejected() {
        CacheProperties properties = new CacheProperties();

        assertThatThrownBy(() -> configuration.cache(properties, environment(false),
                objectMapper, mockProvider()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("provider");
    }

    @Test
    void invalidProviderValueFailsBinding() {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("identity-hub.cache.provider", "invalid");

        assertThatThrownBy(() -> Binder.get(environment)
                .bind("identity-hub.cache", Bindable.of(CacheProperties.class))
                .get())
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void keyFactoryAndHasherAreWiredFromProperties() {
        CacheProperties properties = new CacheProperties();
        properties.setKeyPrefix("custom");
        properties.setKeyHmacSecret("secret");

        assertThat(configuration.cacheKeyFactory(properties).globalPrefix()).isEqualTo("custom");
        assertThat(configuration.cacheKeyHasher(properties).hmacSha256("phone")).isNotBlank();
    }

    private Environment environment(boolean prod) {
        Environment environment = mock(Environment.class);
        when(environment.acceptsProfiles(any(Profiles.class))).thenReturn(prod);
        return environment;
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<StringRedisTemplate> mockProvider() {
        return mock(ObjectProvider.class);
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<StringRedisTemplate> providerOf(StringRedisTemplate template) {
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        when(provider.getObject()).thenReturn(template);
        return provider;
    }
}
