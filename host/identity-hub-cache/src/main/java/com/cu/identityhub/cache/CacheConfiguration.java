package com.cu.identityhub.cache;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.core.cache.CacheFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * 缓存装配：按配置选择 memory 或 Redis 实现。
 *
 * @author kewen
 * @since 2026-12-08
 */
@AutoConfiguration
@EnableConfigurationProperties(CacheProperties.class)
public class CacheConfiguration {

    /**
     * 创建缓存实例。
     *
     * @param properties 缓存配置
     * @param environment 运行环境
     * @param objectMapper JSON 序列化器
     * @param redisTemplateProvider Redis 模板
     * @return 缓存实现
     * @throws IllegalStateException provider 缺失、非法或生产环境误用 memory 时抛出
     */
    @Bean
    public Cache cache(CacheProperties properties,
                       Environment environment,
                       ObjectMapper objectMapper,
                       ObjectProvider<StringRedisTemplate> redisTemplateProvider) {
        CacheProvider provider = properties.getProvider();
        if (provider == null) {
            throw new IllegalStateException("identity-hub.cache.provider is required");
        }
        if (provider == CacheProvider.MEMORY && environment.acceptsProfiles(Profiles.of("prod"))) {
            throw new IllegalStateException("Production profile must use identity-hub.cache.provider=redis");
        }
        return switch (provider) {
            case MEMORY -> new InMemoryCache(objectMapper, properties.getMemory().getMaxEntries());
            case REDIS -> new RedisCache(redisTemplateProvider.getObject(), objectMapper);
        };
    }

    /**
     * 创建缓存作用域工厂。
     *
     * @param cache 底层缓存
     * @param keyFactory key 工厂
     * @return 作用域工厂
     */
    @Bean
    public CacheFactory cacheFactory(Cache cache, CacheKeyFactory keyFactory) {
        return (domain, component, version) -> keyFactory.scoped(cache, domain, component, "0", version);
    }

    /**
     * 创建缓存 key 工厂。
     *
     * @param properties 缓存配置
     * @return key 工厂
     */
    @Bean
    public CacheKeyFactory cacheKeyFactory(CacheProperties properties) {
        return new CacheKeyFactory(properties.getKeyPrefix());
    }

    /**
     * 创建敏感 key 摘要工具。
     *
     * @param properties 缓存配置
     * @return 摘要工具
     */
    @Bean
    public CacheKeyHasher cacheKeyHasher(CacheProperties properties) {
        return new CacheKeyHasher(properties.getKeyHmacSecret());
    }
}
