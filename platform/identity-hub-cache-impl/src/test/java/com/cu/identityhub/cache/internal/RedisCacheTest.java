package com.cu.identityhub.cache.internal;

import com.cu.identityhub.cache.Cache;
import org.junit.jupiter.api.AfterEach;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.ObjectMapper;

/**
 * RedisCache 契约测试；无 Docker 环境时自动跳过。
 *
 * @author kewen
 * @since 2026-12-08
 */
@Testcontainers(disabledWithoutDocker = true)
class RedisCacheTest extends CacheContractTest {

    /** Redis 测试容器。 */
    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine")
            .withExposedPorts(6379);

    /** 当前测试使用的连接工厂。 */
    private LettuceConnectionFactory connectionFactory;

    @Override
    protected Cache createCache() {
        RedisStandaloneConfiguration configuration = new RedisStandaloneConfiguration(
                REDIS.getHost(), REDIS.getMappedPort(6379));
        connectionFactory = new LettuceConnectionFactory(configuration);
        connectionFactory.afterPropertiesSet();
        StringRedisTemplate template = new StringRedisTemplate(connectionFactory);
        template.afterPropertiesSet();
        return new RedisCache(template, new ObjectMapper());
    }

    @AfterEach
    void closeConnectionFactory() {
        if (connectionFactory != null) {
            connectionFactory.destroy();
        }
    }
}
