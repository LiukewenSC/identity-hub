package com.cu.identityhub.mq;

import com.cu.identityhub.core.mq.InboundMessage;
import com.cu.identityhub.core.mq.MessageListener;
import com.cu.identityhub.core.mq.MqException;
import com.cu.identityhub.core.mq.TopicNames;
import org.aopalliance.aop.Advice;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.amqp.rabbit.retry.MessageRecoverer;
import org.springframework.amqp.rabbit.retry.RepublishMessageRecoverer;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.SmartInitializingSingleton;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * RabbitMQ 监听器注册器：声明拓扑、创建每主题一个容器，并在单例创建后启动。
 *
 * <p>监听器正常返回后自动确认；抛出异常时按配置有界重试，耗尽后转入该主题的
 * 死信队列。拓扑声明失败会中断启动，不允许在队列缺失时开始消费。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
final class RabbitListenerRegistrar implements SmartInitializingSingleton, DisposableBean {

    /** 拓扑与消费日志；只记录主题、messageId 与异常，不记录消息体。 */
    private static final Logger log = LoggerFactory.getLogger(RabbitListenerRegistrar.class);

    /** 最大退避间隔上限。 */
    private static final long MAX_BACKOFF_MILLIS = 30_000L;

    /** AMQP 管理接口。 */
    private final AmqpAdmin admin;

    /** 连接工厂。 */
    private final ConnectionFactory connectionFactory;

    /** Rabbit 模板，用于死信重投。 */
    private final RabbitTemplate rabbitTemplate;

    /** 编解码器。 */
    private final MqMessageCodec codec;

    /** 拓扑命名。 */
    private final RabbitTopology topology;

    /** 已声明主题注册表。 */
    private final RabbitTopicRegistry topicRegistry;

    /** 消息配置。 */
    private final MqProperties properties;

    /** 监听器列表。 */
    private final List<MessageListener<?>> listeners;

    /** 已创建的容器。 */
    private final List<SimpleMessageListenerContainer> containers = new CopyOnWriteArrayList<>();

    /** 已注册主题，用于拒绝重复监听。 */
    private final Set<String> topics = new HashSet<>();

    /**
     * 创建注册器。
     *
     * @param admin              AMQP 管理接口
     * @param connectionFactory  连接工厂
     * @param rabbitTemplate     Rabbit 模板
     * @param codec              编解码器
     * @param topology           拓扑命名
     * @param topicRegistry      已声明主题注册表
     * @param properties         消息配置
     * @param listeners          监听器列表
     */
    RabbitListenerRegistrar(AmqpAdmin admin,
                            ConnectionFactory connectionFactory,
                            RabbitTemplate rabbitTemplate,
                            MqMessageCodec codec,
                            RabbitTopology topology,
                            RabbitTopicRegistry topicRegistry,
                            MqProperties properties,
                            List<MessageListener<?>> listeners) {
        this.admin = admin;
        this.connectionFactory = connectionFactory;
        this.rabbitTemplate = rabbitTemplate;
        this.codec = codec;
        this.topology = topology;
        this.topicRegistry = topicRegistry;
        this.properties = properties;
        this.listeners = List.copyOf(listeners);
    }

    @Override
    public void afterSingletonsInstantiated() {
        int concurrency = properties.getRabbitmq().getConcurrency();
        int maxConcurrency = properties.getRabbitmq().getMaxConcurrency();
        if (maxConcurrency < concurrency) {
            throw new IllegalArgumentException(
                    "identity-hub.mq.rabbitmq.max-concurrency must be >= concurrency");
        }
        MqProperties.Retry retryConfig = properties.getRabbitmq().getRetry();
        // 写成 !(>= 1) 是为了让 NaN 也被拒绝（NaN < 1 恒为 false，旧写法会放行）；
        // 间隔为零或负数直接拒绝而非静默钳成 1ms，避免配置错误被掩盖。
        if (!(retryConfig.getMultiplier() >= 1.0)) {
            throw new IllegalArgumentException(
                    "identity-hub.mq.rabbitmq.retry.multiplier must be >= 1");
        }
        if (retryConfig.getInitialInterval() == null || retryConfig.getInitialInterval().isZero()
                || retryConfig.getInitialInterval().isNegative()) {
            throw new IllegalArgumentException(
                    "identity-hub.mq.rabbitmq.retry.initial-interval must be positive");
        }
        if (admin instanceof RabbitAdmin rabbitAdmin) {
            rabbitAdmin.setIgnoreDeclarationExceptions(false);
        }
        admin.declareExchange(topology.exchange());
        admin.declareExchange(topology.deadLetterExchange());
        for (MessageListener<?> listener : listeners) {
            register(listener);
        }
        containers.forEach(SimpleMessageListenerContainer::start);
        log.info("RabbitMQ message consumers started: topics={}", topics);
    }

    /** 注册单个监听器：声明队列、死信与绑定，并创建容器。 */
    private <T> void register(MessageListener<T> listener) {
        String topic = TopicNames.requireValid(listener.topic());
        Class<T> payloadType = listener.payloadType();
        if (payloadType == null) {
            throw new IllegalArgumentException("payloadType is required for topic: " + topic);
        }
        if (!topics.add(topic)) {
            throw new IllegalStateException("Duplicate listener for topic: " + topic);
        }
        admin.declareQueue(topology.queue(topic));
        admin.declareQueue(topology.deadLetterQueue(topic));
        admin.declareBinding(topology.binding(topic));
        admin.declareBinding(topology.deadLetterBinding(topic));
        topicRegistry.register(topic);

        SimpleMessageListenerContainer container =
                new SimpleMessageListenerContainer(connectionFactory);
        container.setQueueNames(topology.queueName(topic));
        container.setAcknowledgeMode(AcknowledgeMode.AUTO);
        container.setDefaultRequeueRejected(false);
        container.setPrefetchCount(properties.getRabbitmq().getPrefetch());
        container.setConcurrentConsumers(properties.getRabbitmq().getConcurrency());
        container.setMaxConcurrentConsumers(properties.getRabbitmq().getMaxConcurrency());
        container.setAutoStartup(false);
        container.setAdviceChain(retryInterceptor(topic));
        container.setMessageListener(message -> handle(listener, payloadType, message));
        containers.add(container);
    }

    /** 创建有界重试拦截器：耗尽后把原消息重投到该主题死信队列。 */
    private Advice retryInterceptor(String topic) {
        MqProperties.Retry retry = properties.getRabbitmq().getRetry();
        long initialInterval = Math.max(1L, retry.getInitialInterval().toMillis());
        long maxInterval = (long) Math.min(MAX_BACKOFF_MILLIS,
                initialInterval * Math.pow(retry.getMultiplier(),
                        Math.max(0, retry.getMaxAttempts() - 1)));
        RepublishMessageRecoverer republish = new RepublishMessageRecoverer(
                rabbitTemplate,
                topology.deadLetterExchangeName(),
                topology.deadLetterRoutingKey(topic));
        MessageRecoverer recoverer = (message, cause) -> {
            log.error("Rabbit message moved to DLQ: topic={}, messageId={}",
                    topic, message.getMessageProperties().getMessageId(), cause);
            republish.recover(message, cause);
        };
        return RetryInterceptorBuilder.stateless()
                .maxRetries(Math.max(0, retry.getMaxAttempts() - 1))
                .backOffOptions(initialInterval, retry.getMultiplier(), maxInterval)
                .recoverer(recoverer)
                .build();
    }

    /** 解码并按监听器声明类型投递；异常交由重试拦截器处理。 */
    private <T> void handle(MessageListener<T> listener, Class<T> payloadType, Message message) {
        InboundMessage<T> inbound;
        try {
            inbound = codec.decode(message.getBody(), payloadType);
        } catch (MqException e) {
            throw new IllegalStateException("Failed to decode Rabbit message", e);
        }
        // 信封 topic 必须与订阅主题一致；错投消息走重试后进 DLQ，不得按错位主题的监听器交付。
        if (!listener.topic().equals(inbound.topic())) {
            throw new IllegalStateException("Rabbit message topic mismatch: subscribed="
                    + listener.topic() + ", envelope=" + inbound.topic());
        }
        try {
            listener.onMessage(inbound);
        } catch (Exception e) {
            throw new IllegalStateException("Rabbit message listener failed", e);
        }
    }

    @Override
    public void destroy() {
        for (SimpleMessageListenerContainer container : containers) {
            try {
                container.stop();
            } catch (RuntimeException e) {
                log.warn("Failed to stop Rabbit listener container", e);
            }
            try {
                container.destroy();
            } catch (RuntimeException e) {
                log.warn("Failed to destroy Rabbit listener container", e);
            }
        }
        containers.clear();
    }
}
