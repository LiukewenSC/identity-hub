package com.cu.identityhub.mq;

import com.cu.identityhub.core.mq.MessageListener;
import com.cu.identityhub.core.mq.MessagePublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * RabbitMQ 消息装配：仅在 {@code identity-hub.mq.provider=rabbitmq} 时生效。
 *
 * <p>开启 correlated publisher confirm 与 mandatory return；启动时声明拓扑并在
 * 全部单例创建后启动监听容器。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "identity-hub.mq", name = "provider", havingValue = "rabbitmq")
class RabbitMqConfiguration {

    /** 装配日志。 */
    private static final Logger log = LoggerFactory.getLogger(RabbitMqConfiguration.class);

    /**
     * 创建拓扑命名。
     *
     * @param properties 消息配置
     * @return 拓扑命名
     */
    @Bean
    RabbitTopology rabbitTopology(MqProperties properties) {
        return new RabbitTopology(properties);
    }

    /**
     * 创建已声明主题注册表。
     *
     * @return 主题注册表
     */
    @Bean
    RabbitTopicRegistry rabbitTopicRegistry() {
        return new RabbitTopicRegistry();
    }

    /**
     * 创建 RabbitMQ 发送实现。
     *
     * @param template      Rabbit 模板
     * @param codec         编解码器
     * @param topology      拓扑命名
     * @param topicRegistry 已声明主题注册表
     * @param properties    消息配置
     * @return 发送实现
     */
    @Bean
    MessagePublisher rabbitMessagePublisher(RabbitTemplate template,
                                            MqMessageCodec codec,
                                            RabbitTopology topology,
                                            RabbitTopicRegistry topicRegistry,
                                            MqProperties properties) {
        log.info("RabbitMQ message provider enabled: exchange={}", topology.exchangeName());
        return new RabbitMessagePublisher(
                template, codec, topology, topicRegistry, properties.getPublishConfirmTimeout());
    }

    /**
     * 创建 RabbitMQ 监听注册器。
     *
     * @param admin             AMQP 管理接口
     * @param connectionFactory 连接工厂
     * @param template          Rabbit 模板
     * @param codec             编解码器
     * @param topology          拓扑命名
     * @param topicRegistry     已声明主题注册表
     * @param properties        消息配置
     * @param listeners         监听器列表
     * @return 监听注册器
     */
    @Bean
    RabbitListenerRegistrar rabbitListenerRegistrar(AmqpAdmin admin,
                                                    ConnectionFactory connectionFactory,
                                                    RabbitTemplate template,
                                                    MqMessageCodec codec,
                                                    RabbitTopology topology,
                                                    RabbitTopicRegistry topicRegistry,
                                                    MqProperties properties,
                                                    List<MessageListener<?>> listeners) {
        return new RabbitListenerRegistrar(
                admin, connectionFactory, template, codec, topology, topicRegistry, properties, listeners);
    }

    /**
     * 创建死信队列深度监控。
     *
     * @param admin         AMQP 管理接口
     * @param topology      拓扑命名
     * @param topicRegistry 已声明主题注册表
     * @param properties    消息配置
     * @return 死信队列监控
     */
    @Bean
    MqDlqMonitor mqDlqMonitor(AmqpAdmin admin, RabbitTopology topology,
                             RabbitTopicRegistry topicRegistry, MqProperties properties) {
        return new MqDlqMonitor(admin, topology, topicRegistry, properties);
    }

    /**
     * 强制开启 publisher confirm 与 return；不依赖外部配置是否写全。
     *
     * @return 连接工厂后处理器
     */
    @Bean
    static BeanPostProcessor rabbitPublisherConfirmPostProcessor() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof CachingConnectionFactory factory) {
                    factory.setPublisherConfirmType(
                            CachingConnectionFactory.ConfirmType.CORRELATED);
                    factory.setPublisherReturns(true);
                }
                return bean;
            }
        };
    }
}
