package com.cu.identityhub.mq.internal;

import org.junit.jupiter.api.Test;
import org.springframework.boot.amqp.autoconfigure.RabbitAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 broker 不可用时 RabbitMQ 拓扑声明失败并拒绝启动。
 *
 * @author kewen
 * @since 2026-12-14
 */
class RabbitMqStartupTest {

    @Test
    void failsWhenBrokerIsUnavailable() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        RabbitAutoConfiguration.class, MqConfiguration.class))
                .withBean(ObjectMapper.class, ObjectMapper::new)
                .withPropertyValues(
                        "identity-hub.mq.provider=rabbitmq",
                        "spring.rabbitmq.port=1",
                        "spring.rabbitmq.connection-timeout=200ms")
                .run(context -> assertThat(context).hasFailed());
    }
}
