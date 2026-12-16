package com.cu.identityhub.host.audit.internal;

import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.core.mq.MessagePublisher;
import com.cu.identityhub.core.mq.MqException;
import com.cu.identityhub.core.mq.OutboundMessage;
import com.cu.identityhub.core.mq.PublishReceipt;
import com.cu.identityhub.host.audit.AuditActorType;
import com.cu.identityhub.host.audit.AuditCategory;
import com.cu.identityhub.host.audit.AuditEventCommand;
import com.cu.identityhub.host.audit.AuditOutcome;
import com.cu.identityhub.host.audit.internal.config.AuditProperties;
import com.cu.identityhub.host.audit.internal.config.AuditRepositoryProvider;
import com.cu.identityhub.host.audit.internal.dispatch.AuditDispatcher;
import com.cu.identityhub.host.audit.internal.model.AuditEventPayload;
import com.cu.identityhub.host.audit.internal.sanitize.AuditIdentifierDigest;
import com.cu.identityhub.host.audit.internal.sanitize.AuditSanitizer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * 验证审计记录入口的异步发布、失败隔离与队列满丢弃。
 *
 * @author kewen
 * @since 2026-12-14
 */
class DefaultAuditRecorderTest {

    @Test
    void publishesSanitizedEventWithExplicitContext() throws Exception {
        RecordingPublisher publisher = new RecordingPublisher();
        AuditDispatcher dispatcher = newDispatcher(publisher, 16);
        DefaultAuditRecorder recorder = newRecorder(dispatcher);
        try {
            recorder.record(command());

            assertThat(publisher.received.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(publisher.messages).hasSize(1);
            OutboundMessage message = publisher.messages.get(0);
            assertThat(message.topic()).isEqualTo("audit.event.v1");
            assertThat(message.context().actorId()).isEqualTo("7");
            // 追踪标识在净化时已摘要，MQ 上下文与载荷都只携带摘要，原文不进入消息。
            assertThat(message.context().traceId())
                    .isEqualTo(AuditIdentifierDigest.digest("TRACE-1"))
                    .isNotEqualTo("TRACE-1");
            assertThat(message.payload()).isInstanceOf(AuditEventPayload.class);
            AuditEventPayload payload = (AuditEventPayload) message.payload();
            assertThat(payload.traceId()).isEqualTo(message.context().traceId());
            assertThat(payload.action()).isEqualTo("admin.user.updated");
            assertThat(payload.category()).isEqualTo(AuditCategory.ADMIN_OP);
            assertThat(payload.detailJson()).contains("\"note\":\"ok\"");
        } finally {
            dispatcher.destroy();
        }
    }

    @Test
    void swallowsPublisherFailure() throws Exception {
        FailingPublisher publisher = new FailingPublisher();
        AuditDispatcher dispatcher = newDispatcher(publisher, 16);
        DefaultAuditRecorder recorder = newRecorder(dispatcher);
        try {
            assertThatCode(() -> recorder.record(command())).doesNotThrowAnyException();
            assertThat(publisher.called.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(recorder).isNotNull();
        } finally {
            dispatcher.destroy();
        }
    }

    @Test
    void swallowsErrorThrownBySanitizer() {
        AuditSanitizer failing = org.mockito.Mockito.mock(AuditSanitizer.class);
        org.mockito.Mockito.when(failing.sanitize(org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.anyLong(),
                        org.mockito.ArgumentMatchers.any()))
                .thenThrow(new StackOverflowError("simulated"));
        AuditDispatcher dispatcher = org.mockito.Mockito.mock(AuditDispatcher.class);
        DefaultAuditRecorder recorder = new DefaultAuditRecorder(
                failing, dispatcher, new SnowflakeIdGenerator(1, 1));

        assertThatCode(() -> recorder.record(command())).doesNotThrowAnyException();
    }

    @Test
    void dropsWhenHandoffQueueIsFullWithoutBlocking() throws Exception {
        BlockingPublisher publisher = new BlockingPublisher();
        AuditDispatcher dispatcher = newDispatcher(publisher, 1);
        DefaultAuditRecorder recorder = newRecorder(dispatcher);
        try {
            recorder.record(command());
            assertThat(publisher.entered.await(2, TimeUnit.SECONDS)).isTrue();
            recorder.record(command());
            recorder.record(command());
            assertThat(dispatcher.droppedCount()).isGreaterThanOrEqualTo(1);
        } finally {
            publisher.release.countDown();
            dispatcher.destroy();
        }
    }

    private DefaultAuditRecorder newRecorder(AuditDispatcher dispatcher) {
        return new DefaultAuditRecorder(new AuditSanitizer(new ObjectMapper()), dispatcher,
                new SnowflakeIdGenerator(1, 1));
    }

    private AuditDispatcher newDispatcher(MessagePublisher publisher, int capacity) {
        AuditProperties properties = new AuditProperties();
        properties.setRepository(AuditRepositoryProvider.MYSQL);
        properties.getDispatch().setQueueCapacity(capacity);
        properties.getDispatch().setDrainTimeout(java.time.Duration.ofSeconds(1));
        AuditDispatcher dispatcher = new AuditDispatcher(publisher, properties);
        dispatcher.afterPropertiesSet();
        return dispatcher;
    }

    private AuditEventCommand command() {
        return AuditEventCommand.builder()
                .category(AuditCategory.ADMIN_OP)
                .action("admin.user.updated")
                .outcome(AuditOutcome.SUCCESS)
                .actor(AuditActorType.ADMIN, "7", "管理员")
                .target("USER", "42", "alice")
                .traceId("TRACE-1")
                .detail(java.util.Map.of("note", "ok"))
                .build();
    }

    /**
     * 记录型发布器：保存消息并以计数放行测试线程。
     *
     * @author kewen
     * @since 2026-12-14
     */
    private static class RecordingPublisher implements MessagePublisher {

        private final List<OutboundMessage> messages = new CopyOnWriteArrayList<>();
        private final CountDownLatch received = new CountDownLatch(1);

        @Override
        public PublishReceipt publish(OutboundMessage message) {
            messages.add(message);
            received.countDown();
            return new PublishReceipt(UUID.randomUUID().toString(), Instant.now());
        }
    }

    /**
     * 失败发布器：模拟 broker 不可用。
     *
     * @author kewen
     * @since 2026-12-14
     */
    private static class FailingPublisher implements MessagePublisher {

        private final CountDownLatch called = new CountDownLatch(1);

        @Override
        public PublishReceipt publish(OutboundMessage message) {
            called.countDown();
            throw new MqException("broker unavailable");
        }
    }

    /**
     * 阻塞发布器：让 dispatcher 持有在途消息，以便验证队列满。
     *
     * @author kewen
     * @since 2026-12-14
     */
    private static class BlockingPublisher implements MessagePublisher {

        private final CountDownLatch entered = new CountDownLatch(1);
        private final CountDownLatch release = new CountDownLatch(1);

        @Override
        public PublishReceipt publish(OutboundMessage message) {
            entered.countDown();
            try {
                release.await(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return new PublishReceipt(UUID.randomUUID().toString(), Instant.now());
        }
    }
}
