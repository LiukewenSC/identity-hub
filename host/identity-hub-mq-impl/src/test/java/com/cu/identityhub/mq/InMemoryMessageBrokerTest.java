package com.cu.identityhub.mq;

import com.cu.identityhub.core.mq.InboundMessage;
import com.cu.identityhub.core.mq.MessageContext;
import com.cu.identityhub.core.mq.MessageListener;
import com.cu.identityhub.core.mq.MqException;
import com.cu.identityhub.core.mq.OutboundMessage;
import com.cu.identityhub.core.mq.PublishReceipt;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证进程内消息实现的正常投递、容量拒绝、失败隔离与停机行为。
 *
 * @author kewen
 * @since 2026-12-14
 */
class InMemoryMessageBrokerTest {

    private static final String TOPIC = "test.echo.v1";
    private static final int MAX_BYTES = 8_192;

    private InMemoryMessageBroker broker;

    @AfterEach
    void closeBroker() {
        if (broker != null) {
            broker.close();
        }
    }

    @Test
    void deliversPayloadAndContext() throws Exception {
        RecordingListener listener = new RecordingListener(TOPIC);
        broker = newBroker(2, 2, 1);
        broker.start(List.of(listener));
        MessageContext context = new MessageContext(
                Instant.parse("2026-12-14T09:30:00Z"), "10001", "trace-1", Map.of("source", "admin"));

        PublishReceipt receipt = broker.publish(
                new OutboundMessage(TOPIC, new Payload("hello"), context));

        InboundMessage<Payload> received = listener.await();
        assertNotNull(received);
        assertEquals(receipt.messageId(), received.messageId());
        assertEquals(TOPIC, received.topic());
        assertEquals(context, received.context());
        assertEquals(new Payload("hello"), received.payload());
    }

    @Test
    void rejectsWhenQueueIsFull() throws Exception {
        BlockingListener listener = new BlockingListener(TOPIC);
        broker = newBroker(1, 1, 1);
        broker.start(List.of(listener));

        broker.publish(new OutboundMessage(TOPIC, new Payload("first"), MessageContext.system()));
        assertTrue(listener.entered.await(5, TimeUnit.SECONDS));

        assertThrows(MqException.class, () -> broker.publish(
                new OutboundMessage(TOPIC, new Payload("second"), MessageContext.system())));

        listener.release.countDown();
    }

    @Test
    void handlerFailureDoesNotBlockNextMessage() throws Exception {
        FailingOnceListener listener = new FailingOnceListener(TOPIC);
        broker = newBroker(2, 1, 1);
        broker.start(List.of(listener));

        broker.publish(new OutboundMessage(TOPIC, new Payload("first"), MessageContext.system()));
        broker.publish(new OutboundMessage(TOPIC, new Payload("second"), MessageContext.system()));

        InboundMessage<Payload> received = listener.await();
        assertNotNull(received);
        assertEquals(new Payload("second"), received.payload());
        assertEquals(2, listener.attempts.get());
    }

    @Test
    void rejectsDuplicateTopic() {
        RecordingListener first = new RecordingListener(TOPIC);
        RecordingListener second = new RecordingListener(TOPIC);
        broker = newBroker(2, 1, 1);

        assertThrows(IllegalStateException.class, () -> broker.start(List.of(first, second)));
    }

    @Test
    void rejectsPublishWithoutListener() {
        broker = newBroker(2, 1, 1);
        broker.start(List.of());

        assertThrows(MqException.class, () -> broker.publish(
                new OutboundMessage(TOPIC, new Payload("x"), MessageContext.system())));
    }

    @Test
    void rejectsPublishAfterClose() {
        RecordingListener listener = new RecordingListener(TOPIC);
        broker = newBroker(2, 1, 1);
        broker.start(List.of(listener));
        broker.close();

        assertThrows(MqException.class, () -> broker.publish(
                new OutboundMessage(TOPIC, new Payload("x"), MessageContext.system())));
    }

    @Test
    void closeReturnsAfterDrainTimeout() throws Exception {
        BlockingListener listener = new BlockingListener(TOPIC);
        broker = newBroker(1, 1, 0);
        broker.start(List.of(listener));
        broker.publish(new OutboundMessage(TOPIC, new Payload("slow"), MessageContext.system()));
        assertTrue(listener.entered.await(5, TimeUnit.SECONDS));

        long startedAt = System.nanoTime();
        broker.close();
        long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);

        assertTrue(elapsedMillis < 2_000);
        listener.release.countDown();
    }

    private static InMemoryMessageBroker newBroker(int capacity, int workers, long drainSeconds) {
        MqProperties.InMemory properties = new MqProperties.InMemory();
        properties.setCapacity(capacity);
        properties.setWorkerThreads(workers);
        properties.setDrainTimeout(Duration.ofSeconds(drainSeconds));
        return new InMemoryMessageBroker(new MqMessageCodec(new ObjectMapper(), MAX_BYTES), properties);
    }

    /** 记录消息的测试监听器。 */
    private static final class RecordingListener implements MessageListener<Payload> {

        private final String topic;
        private final BlockingQueue<InboundMessage<Payload>> received = new LinkedBlockingQueue<>();

        private RecordingListener(String topic) {
            this.topic = topic;
        }

        @Override
        public String topic() {
            return topic;
        }

        @Override
        public Class<Payload> payloadType() {
            return Payload.class;
        }

        @Override
        public void onMessage(InboundMessage<Payload> message) {
            received.add(message);
        }

        private InboundMessage<Payload> await() throws InterruptedException {
            return received.poll(5, TimeUnit.SECONDS);
        }
    }

    /** 首次抛异常、后续记录的监听器。 */
    private static final class FailingOnceListener implements MessageListener<Payload> {

        private final String topic;
        private final AtomicInteger attempts = new AtomicInteger();
        private final BlockingQueue<InboundMessage<Payload>> received = new LinkedBlockingQueue<>();

        private FailingOnceListener(String topic) {
            this.topic = topic;
        }

        @Override
        public String topic() {
            return topic;
        }

        @Override
        public Class<Payload> payloadType() {
            return Payload.class;
        }

        @Override
        public void onMessage(InboundMessage<Payload> message) {
            if (attempts.incrementAndGet() == 1) {
                throw new IllegalStateException("first attempt fails");
            }
            received.add(message);
        }

        private InboundMessage<Payload> await() throws InterruptedException {
            return received.poll(5, TimeUnit.SECONDS);
        }
    }

    /** 阻塞直到释放的监听器，用于验证容量与停机。 */
    private static final class BlockingListener implements MessageListener<Payload> {

        private final String topic;
        private final CountDownLatch entered = new CountDownLatch(1);
        private final CountDownLatch release = new CountDownLatch(1);

        private BlockingListener(String topic) {
            this.topic = topic;
        }

        @Override
        public String topic() {
            return topic;
        }

        @Override
        public Class<Payload> payloadType() {
            return Payload.class;
        }

        @Override
        public void onMessage(InboundMessage<Payload> message) {
            entered.countDown();
            try {
                release.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** 测试载荷。 */
    private record Payload(String value) {
    }
}
