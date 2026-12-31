package com.cu.identityhub.mq.internal;

import com.cu.identityhub.mq.MessageListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * 进程内消息装配：仅在 {@code identity-hub.mq.provider=inmemory} 时生效。
 *
 * <p>监听器在全部单例创建后统一注册，避免监听器依赖发送接口时形成循环依赖。
 * 启动时明确告警消息不持久化、仅限单实例。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "identity-hub.mq", name = "provider", havingValue = "inmemory")
class InMemoryMqConfiguration {

    /** 装配告警日志。 */
    private static final Logger log = LoggerFactory.getLogger(InMemoryMqConfiguration.class);

    /**
     * 创建进程内消息实现。
     *
     * @param codec      消息编解码器
     * @param properties 消息配置
     * @return 进程内消息实现
     */
    @Bean(destroyMethod = "close")
    InMemoryMessageBroker inMemoryMessageBroker(MqMessageCodec codec, MqProperties properties) {
        log.warn("In-memory message provider enabled: messages are not persisted, are process-local, "
                + "and may be lost on shutdown; use rabbitmq for multi-instance deployments");
        return new InMemoryMessageBroker(codec, properties.getInmemory());
    }

    /**
     * 创建监听器注册器：全部单例创建后启动 worker 并注册监听器。
     *
     * @param broker    进程内消息实现
     * @param listeners 监听器列表
     * @return 监听器注册器
     */
    @Bean
    InMemoryListenerRegistrar inMemoryListenerRegistrar(
            InMemoryMessageBroker broker, List<MessageListener<?>> listeners) {
        return new InMemoryListenerRegistrar(broker, listeners);
    }
}
