package com.cu.identityhub.mq.internal;

import com.cu.identityhub.mq.MessagePublisher;
import org.springframework.boot.amqp.autoconfigure.RabbitAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * RabbitMQ 实现的共享契约测试；无 Docker 时整类跳过。
 *
 * @author kewen
 * @since 2026-12-14
 */
@Testcontainers(disabledWithoutDocker = true)
class RabbitMqContractTest extends MqContractTest {

    /** RabbitMQ 测试容器。 */
    @Container
    static final RabbitMQContainer RABBIT =
            new RabbitMQContainer(DockerImageName.parse("rabbitmq:4-management"));

    @Override
    protected void withHarness(HarnessTest test) {
        String topic = "test.contract.rabbit."
                + UUID.randomUUID().toString().replace("-", "") + ".v1";
        RecordingListener listener = new RecordingListener(topic);

        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        RabbitAutoConfiguration.class, MqConfiguration.class))
                .withBean(ObjectMapper.class, ObjectMapper::new)
                .withBean(RecordingListener.class, () -> listener)
                .withPropertyValues(
                        "identity-hub.mq.provider=rabbitmq",
                        "identity-hub.mq.max-payload-bytes=1024",
                        "identity-hub.mq.rabbitmq.retry.max-attempts=2",
                        "identity-hub.mq.rabbitmq.retry.initial-interval=10ms",
                        "identity-hub.mq.rabbitmq.retry.multiplier=1",
                        "spring.rabbitmq.host=" + RABBIT.getHost(),
                        "spring.rabbitmq.port=" + RABBIT.getAmqpPort(),
                        "spring.rabbitmq.username=" + RABBIT.getAdminUsername(),
                        "spring.rabbitmq.password=" + RABBIT.getAdminPassword(),
                        "spring.rabbitmq.connection-timeout=2s")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    test.run(context.getBean(MessagePublisher.class), listener);
                });
    }
}
