package com.cu.identityhub.mq;

import com.cu.identityhub.core.mq.InboundMessage;
import com.cu.identityhub.core.mq.MessageContext;
import com.cu.identityhub.core.mq.MessageListener;
import com.cu.identityhub.core.mq.MqException;
import com.cu.identityhub.core.mq.OutboundMessage;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 并发与重复投递专项：容量竞争、同一信封重复解码与消息 ID 稳定性。
 *
 * @author kewen
 * @since 2026-12-14
 */
class InMemoryConcurrencyTest {

    private static final String TOPIC = "test.concurrency.v1";
    private static final int MAX_BYTES = 8_192;

    @Test
    void concurrentPublishOnlyOneSucceedsWhenFull() throws Exception {
        BlockingListener listener = new BlockingListener(TOPIC);
        MqProperties.InMemory properties = new MqProperties.InMemory();
        properties.setCapacity(1);
        properties.setWorkerThreads(1);
        properties.setDrainTimeout(Duration.ofSeconds(1));
        InMemoryMessageBroker broker = new InMemoryMessageBroker(
                new MqMessageCodec(new ObjectMapper(), MAX_BYTES), properties);
        broker.start(List.of(listener));

        ExecutorService executor = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        try {
            for (int i = 0; i < 8; i++) {
                int index = i;
                results.add(executor.submit(() -> {
                    start.await();
                    try {
                        broker.publish(new OutboundMessage(
                                TOPIC, new Payload("message-" + index), MessageContext.system()));
                        return true;
                    } catch (MqException e) {
                        return false;
                    }
                }));
            }
            start.countDown();

            int successes = 0;
            for (Future<Boolean> result : results) {
                if (result.get(5, TimeUnit.SECONDS)) {
                    successes++;
                }
            }
            assertThat(successes).isEqualTo(1);
        } finally {
            listener.release.countDown();
            executor.shutdownNow();
            broker.close();
        }
    }

    @Test
    void sameEnvelopeKeepsMessageIdAndReturnsIndependentPayload() {
        MqMessageCodec codec = new MqMessageCodec(new ObjectMapper(), MAX_BYTES);
        MqMessageCodec.EncodedMessage encoded = codec.encode(new OutboundMessage(
                TOPIC, new Payload("value"), MessageContext.system()));

        InboundMessage<Payload> first = codec.decode(encoded.body(), Payload.class);
        InboundMessage<Payload> second = codec.decode(encoded.body(), Payload.class);

        assertThat(first.messageId()).isEqualTo(encoded.messageId());
        assertThat(second.messageId()).isEqualTo(encoded.messageId());
        assertThat(first.payload()).isNotSameAs(second.payload());
        assertThat(first.payload()).isEqualTo(second.payload());
    }

    @Test
    void rejectsPublishAfterClose() {
        MqProperties.InMemory properties = new MqProperties.InMemory();
        properties.setCapacity(1);
        properties.setWorkerThreads(1);
        properties.setDrainTimeout(Duration.ZERO);
        InMemoryMessageBroker broker = new InMemoryMessageBroker(
                new MqMessageCodec(new ObjectMapper(), MAX_BYTES), properties);
        broker.start(List.of(new BlockingListener(TOPIC)));
        broker.close();

        assertThatThrownBy(() -> broker.publish(
                new OutboundMessage(TOPIC, new Payload("x"), MessageContext.system())))
                .isInstanceOf(MqException.class);
    }

    /** 阻塞直到释放的监听器。 */
    private static final class BlockingListener implements MessageListener<Payload> {

        private final String topic;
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
