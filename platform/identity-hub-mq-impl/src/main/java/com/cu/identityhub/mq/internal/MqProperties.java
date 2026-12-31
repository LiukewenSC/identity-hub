package com.cu.identityhub.mq.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * 消息配置：绑定 identity-hub.mq.*。
 *
 * @author kewen
 * @since 2026-12-14
 */
@Validated
@ConfigurationProperties(prefix = "identity-hub.mq")
public class MqProperties {

    /** 消息实现类型；缺失或非法时启动失败。 */
    @NotNull
    private MqProvider provider;

    /** 队列与交换机名称前缀，修改等同于迁移。 */
    @NotBlank
    private String topicPrefix = "ih.mq";

    /** 序列化后允许的最大消息字节数。 */
    @Min(1)
    private int maxPayloadBytes = 262_144;

    /** RabbitMQ 发布确认等待超时。 */
    @NotNull
    private Duration publishConfirmTimeout = Duration.ofSeconds(5);

    /** 进程内实现配置。 */
    @Valid
    private final InMemory inmemory = new InMemory();

    /** RabbitMQ 实现配置。 */
    @Valid
    private final Rabbit rabbitmq = new Rabbit();

    public MqProvider getProvider() {
        return provider;
    }

    public void setProvider(MqProvider provider) {
        this.provider = provider;
    }

    public String getTopicPrefix() {
        return topicPrefix;
    }

    public void setTopicPrefix(String topicPrefix) {
        this.topicPrefix = topicPrefix;
    }

    public int getMaxPayloadBytes() {
        return maxPayloadBytes;
    }

    public void setMaxPayloadBytes(int maxPayloadBytes) {
        this.maxPayloadBytes = maxPayloadBytes;
    }

    public Duration getPublishConfirmTimeout() {
        return publishConfirmTimeout;
    }

    public void setPublishConfirmTimeout(Duration publishConfirmTimeout) {
        this.publishConfirmTimeout = publishConfirmTimeout;
    }

    public InMemory getInmemory() {
        return inmemory;
    }

    public Rabbit getRabbitmq() {
        return rabbitmq;
    }

    /**
     * 进程内实现配置。
     *
     * @author kewen
     * @since 2026-12-14
     */
    public static class InMemory {

        /** 每个主题的队列容量；达到上限时拒绝新消息。 */
        @Min(1)
        private int capacity = 1_000;

        /** 消费 worker 线程数。 */
        @Min(1)
        private int workerThreads = 2;

        /** 停机时尽力处理剩余消息的时限。 */
        @NotNull
        private Duration drainTimeout = Duration.ofSeconds(5);

        public int getCapacity() {
            return capacity;
        }

        public void setCapacity(int capacity) {
            this.capacity = capacity;
        }

        public int getWorkerThreads() {
            return workerThreads;
        }

        public void setWorkerThreads(int workerThreads) {
            this.workerThreads = workerThreads;
        }

        public Duration getDrainTimeout() {
            return drainTimeout;
        }

        public void setDrainTimeout(Duration drainTimeout) {
            this.drainTimeout = drainTimeout;
        }
    }

    /**
     * RabbitMQ 实现配置。
     *
     * @author kewen
     * @since 2026-12-14
     */
    public static class Rabbit {

        /** 消费者重试配置。 */
        @Valid
        private final Retry retry = new Retry();

        /** 每个消费者的预取数量。 */
        @Min(1)
        private int prefetch = 20;

        /** 每个主题的初始消费者并发数。 */
        @Min(1)
        private int concurrency = 1;

        /** 每个主题的最大消费者并发数。 */
        @Min(1)
        private int maxConcurrency = 4;

        /** 是否启用死信队列深度日志监控。 */
        private boolean dlqMonitorEnabled = true;

        /** 死信队列深度检查间隔。 */
        @NotNull
        private Duration dlqMonitorInterval = Duration.ofSeconds(60);

        public Retry getRetry() {
            return retry;
        }

        public int getPrefetch() {
            return prefetch;
        }

        public void setPrefetch(int prefetch) {
            this.prefetch = prefetch;
        }

        public int getConcurrency() {
            return concurrency;
        }

        public void setConcurrency(int concurrency) {
            this.concurrency = concurrency;
        }

        public int getMaxConcurrency() {
            return maxConcurrency;
        }

        public void setMaxConcurrency(int maxConcurrency) {
            this.maxConcurrency = maxConcurrency;
        }

        public boolean isDlqMonitorEnabled() {
            return dlqMonitorEnabled;
        }

        public void setDlqMonitorEnabled(boolean dlqMonitorEnabled) {
            this.dlqMonitorEnabled = dlqMonitorEnabled;
        }

        public Duration getDlqMonitorInterval() {
            return dlqMonitorInterval;
        }

        public void setDlqMonitorInterval(Duration dlqMonitorInterval) {
            this.dlqMonitorInterval = dlqMonitorInterval;
        }
    }

    /**
     * RabbitMQ 消费者重试配置。
     *
     * @author kewen
     * @since 2026-12-14
     */
    public static class Retry {

        /** 最大尝试次数，包含首次处理。 */
        @Min(1)
        private int maxAttempts = 3;

        /** 首次重试间隔。 */
        @NotNull
        private Duration initialInterval = Duration.ofSeconds(1);

        /** 退避倍率；启动时由实现校验不小于 1。 */
        private double multiplier = 2.0;

        public int getMaxAttempts() {
            return maxAttempts;
        }

        public void setMaxAttempts(int maxAttempts) {
            this.maxAttempts = maxAttempts;
        }

        public Duration getInitialInterval() {
            return initialInterval;
        }

        public void setInitialInterval(Duration initialInterval) {
            this.initialInterval = initialInterval;
        }

        public double getMultiplier() {
            return multiplier;
        }

        public void setMultiplier(double multiplier) {
            this.multiplier = multiplier;
        }
    }
}
