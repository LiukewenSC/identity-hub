package com.cu.identityhub.mq;

import com.cu.identityhub.core.mq.InboundMessage;
import com.cu.identityhub.core.mq.MessageContext;
import com.cu.identityhub.core.mq.MessageListener;
import com.cu.identityhub.core.mq.MessagePublisher;
import com.cu.identityhub.core.mq.MqException;
import com.cu.identityhub.core.mq.OutboundMessage;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 消息实现共享契约：正常投递、上下文保留、重复投递、载荷上限与主题校验。
 *
 * <p>子类负责提供一套已启动的实现与监听器；同一套用例必须同时通过 inmemory 与
 * RabbitMQ。实现专属的重试、死信、容量与停机行为由各自测试补充。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
abstract class MqContractTest {

    /**
     * 在已启动的实现上执行断言。
     *
     * @param publisher 发送实现
     * @param listener  已注册的监听器
     * @throws Exception 断言或等待失败
     */
    @FunctionalInterface
    protected interface HarnessTest {
        void run(MessagePublisher publisher, RecordingListener listener) throws Exception;
    }

    /**
     * 创建实现、注册监听器并执行断言；结束后必须关闭实现。
     *
     * @param test 断言
     * @throws Exception 创建、执行或关闭失败
     */
    protected abstract void withHarness(HarnessTest test) throws Exception;

    @Test
    void deliversPayloadAndContext() throws Exception {
        withHarness((publisher, listener) -> {
            MessageContext context = new MessageContext(
                    Instant.parse("2026-12-14T09:30:00Z"),
                    "10001",
                    "trace-1",
                    Map.of("source", "contract"));

            publisher.publish(new OutboundMessage(
                    listener.topic(), new Payload("hello"), context));

            InboundMessage<Payload> received = listener.await();
            assertThat(received).isNotNull();
            assertThat(received.topic()).isEqualTo(listener.topic());
            assertThat(received.context()).isEqualTo(context);
            assertThat(received.payload()).isEqualTo(new Payload("hello"));
        });
    }

    @Test
    void deliversDuplicateMessages() throws Exception {
        withHarness((publisher, listener) -> {
            OutboundMessage message = new OutboundMessage(
                    listener.topic(), new Payload("duplicate"), MessageContext.system());

            publisher.publish(message);
            publisher.publish(message);

            assertThat(listener.await()).isNotNull();
            assertThat(listener.await()).isNotNull();
        });
    }

    @Test
    void rejectsOversizedPayload() throws Exception {
        withHarness((publisher, listener) -> {
            OutboundMessage message = new OutboundMessage(
                    listener.topic(),
                    new Payload("x".repeat(4_096)),
                    MessageContext.system());

            assertThatThrownBy(() -> publisher.publish(message))
                    .isInstanceOf(MqException.class);
        });
    }

    @Test
    void rejectsInvalidTopicBeforeSending() {
        assertThatThrownBy(() -> new OutboundMessage(
                "invalid", new Payload("x"), MessageContext.system()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    /** 记录消息的契约测试监听器。 */
    static final class RecordingListener implements MessageListener<Payload> {

        private final String topic;
        private final BlockingQueue<InboundMessage<Payload>> received = new LinkedBlockingQueue<>();

        RecordingListener(String topic) {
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

        InboundMessage<Payload> await() throws InterruptedException {
            return received.poll(10, TimeUnit.SECONDS);
        }
    }

    /** 契约测试载荷。 */
    record Payload(String value) {
    }
}
