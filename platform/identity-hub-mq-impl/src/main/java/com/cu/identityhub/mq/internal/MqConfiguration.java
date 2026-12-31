package com.cu.identityhub.mq.internal;

import com.cu.identityhub.mq.MessagePublisher;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.ObjectMapper;

/**
 * 消息装配入口：按 provider 选择内存或 RabbitMQ 实现，并注册监听容器。
 *
 * @author kewen
 * @since 2026-12-14
 */
@AutoConfiguration
@EnableConfigurationProperties(MqProperties.class)
@Import({InMemoryMqConfiguration.class, RabbitMqConfiguration.class})
public class MqConfiguration {

    /**
     * 创建消息编解码器；两种实现共用同一套序列化规则。
     *
     * @param objectMapper 应用共享的 JSON 序列化器
     * @param properties   消息配置
     * @return 消息编解码器
     * @throws IllegalStateException provider 缺失时抛出
     */
    @Bean
    MqMessageCodec mqMessageCodec(ObjectMapper objectMapper, MqProperties properties) {
        if (properties.getProvider() == null) {
            throw new IllegalStateException("identity-hub.mq.provider is required");
        }
        return new MqMessageCodec(objectMapper, properties.getMaxPayloadBytes());
    }

    /**
     * 创建装配守卫：provider 与发送实现不匹配时拒绝启动。
     *
     * @param properties 消息配置
     * @param publishers 发送实现提供者
     * @return 装配守卫
     */
    @Bean
    MqProviderGuard mqProviderGuard(MqProperties properties, ObjectProvider<MessagePublisher> publishers) {
        return new MqProviderGuard(properties, publishers);
    }
}
