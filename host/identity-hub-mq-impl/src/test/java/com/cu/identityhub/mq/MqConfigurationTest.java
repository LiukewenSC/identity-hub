package com.cu.identityhub.mq;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.cu.identityhub.core.mq.InboundMessage;
import com.cu.identityhub.core.mq.MessageContext;
import com.cu.identityhub.core.mq.MessageListener;
import com.cu.identityhub.core.mq.MessagePublisher;
import com.cu.identityhub.core.mq.MqException;
import com.cu.identityhub.core.mq.OutboundMessage;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证进程内消息的自动装配、监听器收集、配置校验与启动告警。
 *
 * @author kewen
 * @since 2026-12-14
 */
class MqConfigurationTest {

    private static final String TOPIC = "test.config.v1";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MqConfiguration.class))
            .withBean(ObjectMapper.class, ObjectMapper::new)
            .withPropertyValues("identity-hub.mq.provider=inmemory");

    @Test
    void startsInMemoryPublisherAndDeliversToListener() {
        runner.withUserConfiguration(ListenerConfig.class).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(MessagePublisher.class);

            RecordingListener listener = context.getBean(RecordingListener.class);
            MessagePublisher publisher = context.getBean(MessagePublisher.class);
            publisher.publish(new OutboundMessage(TOPIC, new Payload("hello"), MessageContext.system()));

            assertThat(listener.await()).isNotNull();
        });
    }

    @Test
    void failsWhenProviderIsMissing() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MqConfiguration.class))
                .withBean(ObjectMapper.class, ObjectMapper::new)
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void failsWhenProviderIsIllegal() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MqConfiguration.class))
                .withBean(ObjectMapper.class, ObjectMapper::new)
                .withPropertyValues("identity-hub.mq.provider=bogus")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void failsWhenTwoListenersShareTopic() {
        runner.withUserConfiguration(DuplicateListenerConfig.class)
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void logsInMemoryWarning() {
        Logger logger = (Logger) LoggerFactory.getLogger(InMemoryMqConfiguration.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            runner.run(context -> assertThat(context).hasNotFailed());
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list)
                .anyMatch(event -> event.getFormattedMessage().contains("not persisted"));
    }

    @Test
    void publishingWithoutListenerFails() {
        runner.run(context -> {
            MessagePublisher publisher = context.getBean(MessagePublisher.class);

            assertThatThrownBy(() -> publisher.publish(
                    new OutboundMessage(TOPIC, new Payload("x"), MessageContext.system())))
                    .isInstanceOf(MqException.class);
        });
    }

    /** 注册单个测试监听器。 */
    @Configuration(proxyBeanMethods = false)
    static class ListenerConfig {

        @Bean
        RecordingListener recordingListener() {
            return new RecordingListener(TOPIC);
        }
    }

    /** 同一主题注册两个监听器，用于验证启动失败。 */
    @Configuration(proxyBeanMethods = false)
    static class DuplicateListenerConfig {

        @Bean
        MessageListener<Payload> firstListener() {
            return new RecordingListener(TOPIC);
        }

        @Bean
        MessageListener<Payload> secondListener() {
            return new RecordingListener(TOPIC);
        }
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
            return received.poll(5, TimeUnit.SECONDS);
        }
    }

    /** 测试载荷。 */
    record Payload(String value) {
    }
}
