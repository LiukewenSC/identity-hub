package com.cu.identityhub.host.audit.internal.dispatch;

import com.cu.identityhub.core.mq.MessageContext;
import com.cu.identityhub.core.mq.MessagePublisher;
import com.cu.identityhub.core.mq.OutboundMessage;
import com.cu.identityhub.host.audit.internal.AuditTopics;
import com.cu.identityhub.host.audit.internal.config.AuditProperties;
import com.cu.identityhub.host.audit.internal.model.AuditEventPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 审计 handoff 调度器：请求线程只做非阻塞入队，单守护线程负责发布到 MQ。
 *
 * <p>队列满或停机时丢弃并告警，绝不阻塞调用线程；发布失败只记录 eventId 与异常类，
 * 不记录载荷、凭据或个人信息。MQ 的确认、重试与死信从 broker 接收消息后开始。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
public class AuditDispatcher implements InitializingBean, DisposableBean {

    /** 诊断日志；只记录主题、eventId 与异常类。 */
    private static final Logger log = LoggerFactory.getLogger(AuditDispatcher.class);

    /** 消息发送入口。 */
    private final MessagePublisher publisher;

    /** 审计配置。 */
    private final AuditProperties properties;

    /** 有界待发送队列。 */
    private final BlockingQueue<AuditEventPayload> queue;

    /** 是否停止接收新事件。 */
    private final AtomicBoolean closed = new AtomicBoolean();

    /** 关停与入队互斥锁：保证 closed 检查与 offer 原子，关停间隙入队不会被孤儿化。 */
    private final Object stateLock = new Object();

    /** 丢弃计数。 */
    private final AtomicLong dropped = new AtomicLong();

    /** 单线程调度器。 */
    private volatile ExecutorService executor;

    /**
     * 创建调度器。
     *
     * @param publisher  消息发送入口
     * @param properties 审计配置
     */
    public AuditDispatcher(MessagePublisher publisher, AuditProperties properties) {
        this.publisher = publisher;
        this.properties = properties;
        this.queue = new ArrayBlockingQueue<>(properties.getDispatch().getQueueCapacity());
    }

    /** 启动调度线程。 */
    @Override
    public void afterPropertiesSet() {
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "audit-dispatcher");
            thread.setDaemon(true);
            return thread;
        });
        executor.execute(this::dispatchLoop);
    }

    /**
     * 非阻塞提交一条事件。
     *
     * @param event 净化后的审计事件
     */
    public void offer(AuditEventPayload event) {
        synchronized (stateLock) {
            if (closed.get()) {
                drop(event, "dispatcher is closed");
                return;
            }
            if (!queue.offer(event)) {
                drop(event, "handoff queue is full");
            }
        }
    }

    /**
     * 返回累计丢弃数量。
     *
     * @return 丢弃数量
     */
    public long droppedCount() {
        return dropped.get();
    }

    /** 停止接收并在配置时限内排空。 */
    @Override
    public void destroy() {
        synchronized (stateLock) {
            closed.set(true);
        }
        ExecutorService current = executor;
        if (current == null) {
            return;
        }
        current.shutdown();
        try {
            if (!current.awaitTermination(properties.getDispatch().getDrainTimeout().toMillis(),
                    TimeUnit.MILLISECONDS)) {
                log.warn("Audit dispatcher drain timed out: pending={}", queue.size());
                current.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            current.shutdownNow();
        }
        if (!queue.isEmpty()) {
            // 停机后仍滞留队列的事件按丢弃计数，保证 droppedCount 口径完整。
            int pending = queue.size();
            dropped.addAndGet(pending);
            log.warn("Audit dispatcher stopped with pending events: pending={}", pending);
        }
    }

    private void dispatchLoop() {
        while (!closed.get() || !queue.isEmpty()) {
            AuditEventPayload event;
            try {
                event = queue.poll(1, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            if (event != null) {
                publish(event);
            }
        }
    }

    private void publish(AuditEventPayload event) {
        try {
            publisher.publish(new OutboundMessage(
                    AuditTopics.EVENT_V1,
                    event,
                    new MessageContext(Instant.ofEpochMilli(event.occurredAt()),
                            event.actorId(), event.traceId(), Map.of())));
        } catch (Throwable e) {
            // 发布失败计数并吞掉：非 RuntimeException 若穿透会终止单线程调度循环，后续事件永久停摆。
            long count = dropped.incrementAndGet();
            log.warn("Failed to publish audit event: eventId={}, topic={}, exception={}, droppedTotal={}",
                    event.eventId(), AuditTopics.EVENT_V1, e.getClass().getSimpleName(), count);
        }
    }

    private void drop(AuditEventPayload event, String reason) {
        long count = dropped.incrementAndGet();
        if (count == 1 || count % 1_000 == 0) {
            log.warn("Audit event dropped: eventId={}, reason={}, droppedTotal={}",
                    event.eventId(), reason, count);
        }
    }
}
