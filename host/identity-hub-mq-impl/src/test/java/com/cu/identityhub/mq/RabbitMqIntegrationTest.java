package com.cu.identityhub.mq;

import com.cu.identityhub.core.mq.InboundMessage;
import com.cu.identityhub.core.mq.MessageContext;
import com.cu.identityhub.core.mq.MessageListener;
import com.cu.identityhub.core.mq.MessagePublisher;
import com.cu.identityhub.core.mq.MqException;
import com.cu.identityhub.core.mq.OutboundMessage;
import com.cu.identityhub.core.mq.PublishReceipt;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.amqp.autoconfigure.RabbitAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * RabbitMQ 集成测试：拓扑、发送确认、消费、死信与并发竞争。
 *
 * <p>无 Docker 时整类跳过；本地跳过不等于通过。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
@Testcontainers(disabledWithoutDocker = true)
class RabbitMqIntegrationTest {

    /** RabbitMQ 测试容器。 */
    @Container
    static final RabbitMQContainer RABBIT =
            new RabbitMQContainer(DockerImageName.parse("rabbitmq:4-management"));

    @Test
    void declaresTopologyAndDeliversMessages() {
        String topic = topic();
        RecordingListener listener = new RecordingListener(topic);

        runner(RecordingListener.class, listener).run(context -> {
            assertThat(context).hasNotFailed();
            RabbitTemplate template = context.getBean(RabbitTemplate.class);
            template.execute(channel -> {
                channel.exchangeDeclarePassive("ih.mq.exchange");
                channel.queueDeclarePassive("ih.mq." + topic + ".q");
                channel.queueDeclarePassive("ih.mq." + topic + ".dlq");
                return null;
            });

            MessagePublisher publisher = context.getBean(MessagePublisher.class);
            PublishReceipt receipt = publisher.publish(
                    new OutboundMessage(topic, new Payload("first"), MessageContext.system()));
            PublishReceipt duplicate = publisher.publish(
                    new OutboundMessage(topic, new Payload("second"), MessageContext.system()));

            assertThat(listener.await()).isNotNull();
            assertThat(listener.await()).isNotNull();
            assertThat(receipt.messageId()).isNotEqualTo(duplicate.messageId());
        });
    }

    @Test
    void failsWhenMessageIsUnroutable() {
        String topic = topic();
        String unroutableTopic = topic();
        RecordingListener listener = new RecordingListener(topic);

        runner(RecordingListener.class, listener).run(context -> {
            MessagePublisher publisher = context.getBean(MessagePublisher.class);

            assertThatThrownBy(() -> publisher.publish(
                    new OutboundMessage(unroutableTopic, new Payload("lost"), MessageContext.system())))
                    .isInstanceOf(MqException.class);
        });
    }

    @Test
    void movesPoisonMessageToDeadLetterQueue() {
        String topic = topic();
        FailingListener listener = new FailingListener(topic);

        runner(FailingListener.class, listener).run(context -> {
            MessagePublisher publisher = context.getBean(MessagePublisher.class);
            PublishReceipt receipt = publisher.publish(
                    new OutboundMessage(topic, new Payload("poison"), MessageContext.system()));

            RabbitTemplate template = context.getBean(RabbitTemplate.class);
            Message dead = template.receive("ih.mq." + topic + ".dlq", 10_000);

            assertThat(dead).isNotNull();
            String body = new String(dead.getBody(), StandardCharsets.UTF_8);
            assertThat(body).contains(receipt.messageId());
            assertThat(listener.attempts.get()).isEqualTo(2);
            Long remaining = template.execute(
                    channel -> channel.messageCount("ih.mq." + topic + ".q"));
            assertThat(remaining).isZero();
        });
    }

    @Test
    void competingConsumersHandleEachMessageOnce() throws Exception {
        String topic = topic();
        RecordingListener listener = new RecordingListener(topic);

        runner(RecordingListener.class, listener,
                "identity-hub.mq.rabbitmq.concurrency=2",
                "identity-hub.mq.rabbitmq.max-concurrency=2").run(context -> {
                    MessagePublisher publisher = context.getBean(MessagePublisher.class);
                    for (int i = 0; i < 10; i++) {
                        publisher.publish(new OutboundMessage(
                                topic, new Payload("message-" + i), MessageContext.system()));
                    }

                    Set<String> messageIds = new HashSet<>();
                    for (int i = 0; i < 10; i++) {
                        InboundMessage<Payload> received = listener.await();
                        assertThat(received).isNotNull();
                        messageIds.add(received.messageId());
                    }
                    assertThat(messageIds).hasSize(10);
                });
    }

    private static <T extends MessageListener<?>> ApplicationContextRunner runner(
            Class<T> listenerType, T listener, String... extraProperties) {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        RabbitAutoConfiguration.class, MqConfiguration.class))
                .withBean(ObjectMapper.class, ObjectMapper::new)
                .withBean(listenerType, () -> listener)
                .withPropertyValues(
                        "identity-hub.mq.provider=rabbitmq",
                        "identity-hub.mq.rabbitmq.retry.max-attempts=2",
                        "identity-hub.mq.rabbitmq.retry.initial-interval=10ms",
                        "identity-hub.mq.rabbitmq.retry.multiplier=1",
                        "identity-hub.mq.rabbitmq.prefetch=1",
                        "spring.rabbitmq.host=" + RABBIT.getHost(),
                        "spring.rabbitmq.port=" + RABBIT.getAmqpPort(),
                        "spring.rabbitmq.username=" + RABBIT.getAdminUsername(),
                        "spring.rabbitmq.password=" + RABBIT.getAdminPassword(),
                        "spring.rabbitmq.connection-timeout=2s")
                .withPropertyValues(extraProperties);
    }

    private static String topic() {
        return "test.rabbit." + UUID.randomUUID().toString().replace("-", "") + ".v1";
    }

    /** 记录消息的测试监听器。 */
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

    /** 持续失败的测试监听器。 */
    static final class FailingListener implements MessageListener<Payload> {

        private final String topic;
        private final AtomicInteger attempts = new AtomicInteger();

        FailingListener(String topic) {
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
            attempts.incrementAndGet();
            throw new IllegalStateException("poison message");
        }
    }

    /** 测试载荷。 */
    record Payload(String value) {
    }
}
