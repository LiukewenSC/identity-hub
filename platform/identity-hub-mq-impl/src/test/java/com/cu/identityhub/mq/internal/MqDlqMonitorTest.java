package com.cu.identityhub.mq.internal;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.AmqpAdmin;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证死信队列深度监控的告警、恢复日志与异常隔离。
 *
 * @author kewen
 * @since 2026-12-14
 */
class MqDlqMonitorTest {

    @Test
    void warnsOnBacklogAndLogsRecovery() {
        AmqpAdmin admin = mock(AmqpAdmin.class);
        RabbitTopicRegistry registry = new RabbitTopicRegistry();
        registry.register("audit.event.v1");
        MqProperties properties = new MqProperties();
        MqProperties.Rabbit rabbit = properties.getRabbitmq();
        rabbit.setDlqMonitorEnabled(true);
        rabbit.setDlqMonitorInterval(java.time.Duration.ofSeconds(60));
        MqDlqMonitor monitor = new MqDlqMonitor(admin, new RabbitTopology(properties), registry, properties);

        when(admin.getQueueProperties("ih.mq.audit.event.v1.dlq"))
                .thenReturn(depth(5))
                .thenReturn(depth(0));

        Logger logger = (Logger) LoggerFactory.getLogger(MqDlqMonitor.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            monitor.checkOnce();
            monitor.checkOnce();
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN
                && event.getFormattedMessage().contains("depth=5"));
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.INFO
                && event.getFormattedMessage().contains("recovered"));
    }

    @Test
    void swallowsInspectionFailure() {
        AmqpAdmin admin = mock(AmqpAdmin.class);
        RabbitTopicRegistry registry = new RabbitTopicRegistry();
        registry.register("audit.event.v1");
        MqProperties properties = new MqProperties();
        MqDlqMonitor monitor = new MqDlqMonitor(admin, new RabbitTopology(properties), registry, properties);
        when(admin.getQueueProperties("ih.mq.audit.event.v1.dlq"))
                .thenThrow(new IllegalStateException("broker down"));

        monitor.checkOnce();

        assertThat(monitor).isNotNull();
    }

    private Properties depth(int depth) {
        Properties properties = new Properties();
        properties.put("QUEUE_MESSAGE_COUNT", depth);
        return properties;
    }
}
