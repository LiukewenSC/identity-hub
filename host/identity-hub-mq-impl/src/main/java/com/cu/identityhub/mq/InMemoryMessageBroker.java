package com.cu.identityhub.mq;

import com.cu.identityhub.core.mq.InboundMessage;
import com.cu.identityhub.core.mq.MessageListener;
import com.cu.identityhub.core.mq.MessagePublisher;
import com.cu.identityhub.core.mq.MqException;
import com.cu.identityhub.core.mq.OutboundMessage;
import com.cu.identityhub.core.mq.PublishReceipt;
import com.cu.identityhub.core.mq.TopicNames;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 进程内消息实现：每个主题一个容量信号量，固定 worker 池处理，失败只记录日志。
 *
 * <p>消息不持久化，进程退出即丢失；队列满时拒绝新消息，不淘汰已有消息。监听器
 * 抛出异常时记录包含主题与 messageId 的错误日志并继续处理后续消息，不重试。
 * 仅用于开发、测试或单实例部署。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
final class InMemoryMessageBroker implements MessagePublisher, AutoCloseable {

    /** 进程内消息日志；只记录主题、messageId 与异常，不记录消息体。 */
    private static final Logger log = LoggerFactory.getLogger(InMemoryMessageBroker.class);

    /** 编解码器。 */
    private final MqMessageCodec codec;

    /** 每个主题的在途消息上限。 */
    private final int capacity;

    /** worker 线程数。 */
    private final int workerThreads;

    /** 停机时尽力处理剩余消息的时限。 */
    private final Duration drainTimeout;

    /** 主题到监听注册的映射。 */
    private final Map<String, ListenerRegistration<?>> registrations = new ConcurrentHashMap<>();

    /** 是否已关闭。 */
    private final AtomicBoolean closed = new AtomicBoolean();

    /** worker 线程池；启动后创建。 */
    private volatile ExecutorService executor;

    /**
     * 创建进程内消息实现。
     *
     * @param codec      消息编解码器
     * @param properties 进程内实现配置
     * @throws IllegalArgumentException 容量、线程数或停机时限非法时抛出
     */
    InMemoryMessageBroker(MqMessageCodec codec, MqProperties.InMemory properties) {
        this.codec = Objects.requireNonNull(codec, "codec");
        if (properties.getCapacity() <= 0) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        if (properties.getWorkerThreads() <= 0) {
            throw new IllegalArgumentException("workerThreads must be positive");
        }
        if (properties.getDrainTimeout() == null || properties.getDrainTimeout().isNegative()) {
            throw new IllegalArgumentException("drainTimeout must not be negative");
        }
        this.capacity = properties.getCapacity();
        this.workerThreads = properties.getWorkerThreads();
        this.drainTimeout = properties.getDrainTimeout();
    }

    /**
     * 注册监听器并创建 worker 线程池；必须在应用单例全部创建后调用一次。
     *
     * @param listeners 监听器列表，可为空
     * @throws IllegalStateException 重复调用或同一主题注册多个监听器时抛出
     * @throws IllegalArgumentException 主题或载荷类型非法时抛出
     */
    void start(List<MessageListener<?>> listeners) {
        if (executor != null) {
            throw new IllegalStateException("In-memory message broker is already started");
        }
        for (MessageListener<?> listener : listeners) {
            register(listener);
        }
        this.executor = Executors.newFixedThreadPool(workerThreads, new WorkerThreadFactory());
    }

    @Override
    public PublishReceipt publish(OutboundMessage message) {
        if (closed.get()) {
            throw new MqException("In-memory message broker is closed");
        }
        ListenerRegistration<?> registration = registrations.get(message.topic());
        if (registration == null) {
            throw new MqException("No listener registered for topic: " + message.topic());
        }
        ExecutorService currentExecutor = executor;
        if (currentExecutor == null) {
            throw new MqException("In-memory message broker is not started");
        }
        MqMessageCodec.EncodedMessage encoded = codec.encode(message);
        if (!registration.capacity().tryAcquire()) {
            log.warn("In-memory message queue is full: topic={}", message.topic());
            throw new MqException("In-memory message queue is full for topic: " + message.topic());
        }
        registration.pending().incrementAndGet();
        try {
            currentExecutor.execute(() -> handle(registration, encoded));
        } catch (RejectedExecutionException e) {
            registration.pending().decrementAndGet();
            registration.capacity().release();
            throw new MqException("In-memory message broker is shutting down", e);
        }
        return new PublishReceipt(encoded.messageId(), Instant.now());
    }

    /**
     * 返回当前未处理消息数，主要用于测试与监控。
     *
     * @return 已入队但尚未完成处理的消息数
     */
    int pendingCount() {
        return registrations.values().stream()
                .mapToInt(registration -> registration.pending().get())
                .sum();
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        ExecutorService currentExecutor = executor;
        if (currentExecutor == null) {
            return;
        }
        currentExecutor.shutdown();
        try {
            if (!currentExecutor.awaitTermination(drainTimeout.toMillis(), TimeUnit.MILLISECONDS)) {
                int pending = pendingCount();
                currentExecutor.shutdownNow();
                log.warn("In-memory message broker stopped with {} unprocessed message(s)", pending);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            currentExecutor.shutdownNow();
            log.warn("Interrupted while draining in-memory message broker; {} message(s) may be lost",
                    pendingCount());
        }
    }

    /** 注册单个监听器并校验主题唯一性。 */
    private <T> void register(MessageListener<T> listener) {
        String topic = TopicNames.requireValid(listener.topic());
        Class<T> payloadType = listener.payloadType();
        if (payloadType == null) {
            throw new IllegalArgumentException("payloadType is required for topic: " + topic);
        }
        ListenerRegistration<T> registration = new ListenerRegistration<>(
                topic, listener, payloadType, new Semaphore(capacity), new AtomicInteger());
        ListenerRegistration<?> previous = registrations.putIfAbsent(topic, registration);
        if (previous != null) {
            throw new IllegalStateException("Duplicate listener for topic: " + topic);
        }
    }

    /** 处理一条消息；解码或监听器失败都只记录日志。 */
    private void handle(ListenerRegistration<?> registration, MqMessageCodec.EncodedMessage encoded) {
        try {
            deliver(registration, encoded);
        } catch (Exception e) {
            log.error("In-memory message handling failed: topic={}, messageId={}",
                    registration.topic(), encoded.messageId(), e);
        } finally {
            registration.pending().decrementAndGet();
            registration.capacity().release();
        }
    }

    /** 按监听器声明类型解码并投递；通配捕获保证类型匹配。 */
    private <T> void deliver(ListenerRegistration<T> registration, MqMessageCodec.EncodedMessage encoded)
            throws Exception {
        InboundMessage<T> inbound = codec.decode(encoded.body(), registration.payloadType());
        registration.listener().onMessage(inbound);
    }

    /** 单个主题的监听注册与在途计数。 */
    private record ListenerRegistration<T>(
            String topic,
            MessageListener<T> listener,
            Class<T> payloadType,
            Semaphore capacity,
            AtomicInteger pending) {
    }

    /** worker 线程工厂：守护线程，便于开发环境退出。 */
    private static final class WorkerThreadFactory implements ThreadFactory {

        /** 线程序号。 */
        private final AtomicInteger index = new AtomicInteger();

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "identity-hub-mq-inmemory-" + index.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        }
    }
}
