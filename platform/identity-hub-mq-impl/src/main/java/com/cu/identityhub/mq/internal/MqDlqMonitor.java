package com.cu.identityhub.mq.internal;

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
                || rabbit.getDlqMonitorInterval().isZero()
                || rabbit.getDlqMonitorInterval().toMillis() < 1) {
            // 亚毫秒配置若按毫秒截断会变成 0 周期忙循环锤管理面，启动期直接拒绝。
            throw new IllegalArgumentException(
                    "identity-hub.mq.rabbitmq.dlq-monitor-interval must be at least 1ms");
        }
        long intervalNanos = rabbit.getDlqMonitorInterval().toNanos();
        executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "mq-dlq-monitor");
            thread.setDaemon(true);
            return thread;
        });
        executor.scheduleWithFixedDelay(this::checkOnce, intervalNanos, intervalNanos, TimeUnit.NANOSECONDS);
    }

    /** 执行一次深度检查；测试可直接调用。整体兜底：非 Runtime 异常穿透会取消后续周期调度。 */
    void checkOnce() {
        try {
            for (String topic : topicRegistry.topics()) {
                checkTopic(topic);
            }
        } catch (Throwable e) {
            log.warn("Dead-letter queue inspection failed: exception={}", e.getClass().getSimpleName());
        }
    }

    private void checkTopic(String topic) {
        try {
            Properties queueProperties = admin.getQueueProperties(topology.deadLetterQueueName(topic));
            int depth = queueProperties == null ? -1 : messageCount(queueProperties);
            if (depth < 0) {
                // 深度未知不能当作 0：误报恢复会掩盖真实积压，且会污染上一次深度基线。
                log.warn("RabbitMQ dead-letter queue depth unknown: topic={}", topic);
                return;
            }
            int previous = previousDepths.getOrDefault(topic, 0);
            if (depth > 0) {
                log.warn("RabbitMQ dead-letter queue has messages: topic={}, depth={}", topic, depth);
            } else if (previous > 0) {
                log.info("RabbitMQ dead-letter queue recovered: topic={}", topic);
            }
            previousDepths.put(topic, depth);
        } catch (Throwable e) {
            log.warn("Failed to inspect dead-letter queue: topic={}, exception={}",
                    topic, e.getClass().getSimpleName());
        }
    }

    /** 返回队列深度；管理面未给出可解析计数时返回 -1 表示未知。 */
    private int messageCount(Properties properties) {
        Object value = properties.get("QUEUE_MESSAGE_COUNT");
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text) {
            try {
                return Integer.parseInt(text.trim());
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        return -1;
    }

    @Override
    public void destroy() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }
}
