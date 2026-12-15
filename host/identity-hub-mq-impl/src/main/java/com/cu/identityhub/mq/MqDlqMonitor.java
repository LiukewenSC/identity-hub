package com.cu.identityhub.mq;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.SmartInitializingSingleton;

import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 死信队列深度监控：按主题周期检查 DLQ 消息数，深度大于零记 WARN，恢复记 INFO。
 *
 * <p>不引入 actuator 依赖，也不改变实例健康状态；死信积压不应把仍可服务的实例从负载均衡摘除。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
final class MqDlqMonitor implements SmartInitializingSingleton, DisposableBean {

    /** 监控日志；只记录主题与数量。 */
    private static final Logger log = LoggerFactory.getLogger(MqDlqMonitor.class);

    /** AMQP 管理接口。 */
    private final AmqpAdmin admin;

    /** 拓扑命名。 */
    private final RabbitTopology topology;

    /** 已声明主题注册表。 */
    private final RabbitTopicRegistry topicRegistry;

    /** 消息配置。 */
    private final MqProperties properties;

    /** 上一次观察到的深度，用于恢复日志。 */
    private final Map<String, Integer> previousDepths = new ConcurrentHashMap<>();

    /** 监控调度器。 */
    private ScheduledExecutorService executor;

    /**
     * 创建监控器。
     *
     * @param admin         AMQP 管理接口
     * @param topology      拓扑命名
     * @param topicRegistry 主题注册表
     * @param properties    消息配置
     */
    MqDlqMonitor(AmqpAdmin admin, RabbitTopology topology,
                 RabbitTopicRegistry topicRegistry, MqProperties properties) {
        this.admin = admin;
        this.topology = topology;
        this.topicRegistry = topicRegistry;
        this.properties = properties;
    }

    @Override
    public void afterSingletonsInstantiated() {
        MqProperties.Rabbit rabbit = properties.getRabbitmq();
        if (!rabbit.isDlqMonitorEnabled()) {
            return;
        }
        if (rabbit.getDlqMonitorInterval() == null || rabbit.getDlqMonitorInterval().isNegative()
                || rabbit.getDlqMonitorInterval().isZero()) {
            throw new IllegalArgumentException(
                    "identity-hub.mq.rabbitmq.dlq-monitor-interval must be positive");
        }
        long interval = rabbit.getDlqMonitorInterval().toMillis();
        executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "mq-dlq-monitor");
            thread.setDaemon(true);
            return thread;
        });
        executor.scheduleWithFixedDelay(this::checkOnce, interval, interval, TimeUnit.MILLISECONDS);
    }

    /** 执行一次深度检查；测试可直接调用。 */
    void checkOnce() {
        for (String topic : topicRegistry.topics()) {
            checkTopic(topic);
        }
    }

    private void checkTopic(String topic) {
        try {
            Properties queueProperties = admin.getQueueProperties(topology.deadLetterQueueName(topic));
            int depth = queueProperties == null ? 0 : messageCount(queueProperties);
            int previous = previousDepths.getOrDefault(topic, 0);
            if (depth > 0) {
                log.warn("RabbitMQ dead-letter queue has messages: topic={}, depth={}", topic, depth);
            } else if (previous > 0) {
                log.info("RabbitMQ dead-letter queue recovered: topic={}", topic);
            }
            previousDepths.put(topic, depth);
        } catch (RuntimeException e) {
            log.warn("Failed to inspect dead-letter queue: topic={}, exception={}",
                    topic, e.getClass().getSimpleName());
        }
    }

    private int messageCount(Properties properties) {
        Object value = properties.get("QUEUE_MESSAGE_COUNT");
        return value instanceof Number number ? number.intValue() : 0;
    }

    @Override
    public void destroy() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }
}
