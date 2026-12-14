package com.cu.identityhub.mq;

import com.cu.identityhub.core.mq.InboundMessage;
import com.cu.identityhub.core.mq.MessageContext;
import com.cu.identityhub.core.mq.MessageListener;
import com.cu.identityhub.core.mq.MessagePublisher;
import com.cu.identityhub.core.mq.MqException;
import com.cu.identityhub.core.mq.OutboundMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.amqp.autoconfigure.RabbitAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 本地 RabbitMQ 冒烟测试：通过环境变量启用，用于无 Docker 时验证真实 broker。
 *
 * <p>设置 {@code IDENTITY_HUB_TEST_RABBITMQ_HOST}（及可选的 PORT/USERNAME/PASSWORD）
 * 后运行；未设置时整类跳过。Testcontainers 契约测试仍是正式验证路径。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
@EnabledIfEnvironmentVariable(named = "IDENTITY_HUB_TEST_RABBITMQ_HOST", matches = ".+")
class LocalRabbitMqSmokeTest {

    @Test
    void declaresTopologyDeliversAndRejectsUnroutable() {
        String topic = topic("smoke");
        LocalRecordingListener listener = new LocalRecordingListener(topic);

        runner(listener).run(context -> {
            assertThat(context).hasNotFailed();
            RabbitTemplate template = context.getBean(RabbitTemplate.class);
            template.execute(channel -> {
                channel.exchangeDeclarePassive("ih.mq.exchange");
                channel.queueDeclarePassive("ih.mq." + topic + ".q");
                channel.queueDeclarePassive("ih.mq." + topic + ".dlq");
                return null;
            });

            MessagePublisher publisher = context.getBean(MessagePublisher.class);
            MessageContext messageContext = new MessageContext(
                    java.time.Instant.parse("2026-12-14T09:30:00Z"),
                    "10001",
                    "local-smoke",
                    Map.of("source", "local-rabbit"));
            publisher.publish(new OutboundMessage(topic, new Payload("hello"), messageContext));

            InboundMessage<Payload> received = listener.await();
            assertThat(received).isNotNull();
            assertThat(received.context()).isEqualTo(messageContext);
            assertThat(received.payload()).isEqualTo(new Payload("hello"));

            String unroutable = topic("unroutable");
            assertThatThrownBy(() -> publisher.publish(new OutboundMessage(
                    unroutable, new Payload("lost"), MessageContext.system())))
                    .isInstanceOf(MqException.class);
        });
    }

    @Test
    void movesPoisonMessageToDlq() {
        String topic = topic("poison");
        LocalFailingListener listener = new LocalFailingListener(topic);

        runner(listener).run(context -> {
            MessagePublisher publisher = context.getBean(MessagePublisher.class);
            publisher.publish(new OutboundMessage(
                    topic, new Payload("poison"), MessageContext.system()));

            RabbitTemplate template = context.getBean(RabbitTemplate.class);
            Message dead = template.receive("ih.mq." + topic + ".dlq", 10_000);
            assertThat(dead).isNotNull();
            String body = new String(dead.getBody(), StandardCharsets.UTF_8);
            assertThat(body).contains("poison");
            assertThat(listener.attempts.get()).isEqualTo(2);
        });
    }

    private static ApplicationContextRunner runner(MessageListener<?> listener) {
        String host = env("HOST", "127.0.0.1");
        String port = env("PORT", "5673");
        String username = env("USERNAME", "guest");
        String password = env("PASSWORD", "guest");
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        RabbitAutoConfiguration.class, MqConfiguration.class))
                .withBean(ObjectMapper.class, ObjectMapper::new)
                .withBean(MessageListener.class, () -> listener)
                .withPropertyValues(
                        "identity-hub.mq.provider=rabbitmq",
                        "identity-hub.mq.max-payload-bytes=8192",
                        "identity-hub.mq.rabbitmq.retry.max-attempts=2",
                        "identity-hub.mq.rabbitmq.retry.initial-interval=10ms",
                        "identity-hub.mq.rabbitmq.retry.multiplier=1",
                        "identity-hub.mq.rabbitmq.prefetch=1",
                        "spring.rabbitmq.host=" + host,
                        "spring.rabbitmq.port=" + port,
                        "spring.rabbitmq.username=" + username,
                        "spring.rabbitmq.password=" + password,
                        "spring.rabbitmq.connection-timeout=2s");
    }

    private static String env(String suffix, String defaultValue) {
        return System.getenv().getOrDefault("IDENTITY_HUB_TEST_RABBITMQ_" + suffix, defaultValue);
    }

    private static String topic(String prefix) {
        return "test." + prefix + "." + UUID.randomUUID().toString().replace("-", "") + ".v1";
    }

    /** 记录消息的本地冒烟监听器。 */
    static final class LocalRecordingListener implements MessageListener<Payload> {

        private final String topic;
        private final BlockingQueue<InboundMessage<Payload>> received = new LinkedBlockingQueue<>();

        LocalRecordingListener(String topic) {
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

    /** 持续失败的本地冒烟监听器。 */
    static final class LocalFailingListener implements MessageListener<Payload> {

        private final String topic;
        private final AtomicInteger attempts = new AtomicInteger();

        LocalFailingListener(String topic) {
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
