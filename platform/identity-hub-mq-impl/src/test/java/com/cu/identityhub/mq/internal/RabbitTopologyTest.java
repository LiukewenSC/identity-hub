package com.cu.identityhub.mq.internal;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Queue;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证 RabbitMQ 拓扑命名、持久化与死信参数。
 *
 * @author kewen
 * @since 2026-12-14
 */
class RabbitTopologyTest {

    private static final String TOPIC = "audit.login.v1";

    @Test
    void buildsStableNames() {
        RabbitTopology topology = topology("ih.mq");

        assertEquals("ih.mq.exchange", topology.exchangeName());
        assertEquals("ih.mq.dlx", topology.deadLetterExchangeName());
        assertEquals("ih.mq.audit.login.v1.q", topology.queueName(TOPIC));
        assertEquals("ih.mq.audit.login.v1.dlq", topology.deadLetterQueueName(TOPIC));
        assertEquals("audit.login.v1.dead", topology.deadLetterRoutingKey(TOPIC));
        assertTrue(topology.exchange().isDurable());
        assertTrue(topology.deadLetterExchange().isDurable());
    }

    @Test
    void queueIsDurableWithDeadLetterRouting() {
        Queue queue = topology("ih.mq").queue(TOPIC);

        assertTrue(queue.isDurable());
        assertEquals("ih.mq.dlx", queue.getArguments().get("x-dead-letter-exchange"));
        assertEquals("audit.login.v1.dead", queue.getArguments().get("x-dead-letter-routing-key"));
    }

    @Test
    void deadLetterQueueIsDurable() {
        assertTrue(topology("ih.mq").deadLetterQueue(TOPIC).isDurable());
    }

    @Test
    void rejectsBlankPrefix() {
        assertThrows(IllegalArgumentException.class, () -> topology(" "));
    }

    @Test
    void rejectsPrefixWithWhitespace() {
        assertThrows(IllegalArgumentException.class, () -> topology("ih mq"));
    }

    private static RabbitTopology topology(String prefix) {
        MqProperties properties = new MqProperties();
        properties.setProvider(MqProvider.RABBITMQ);
        properties.setTopicPrefix(prefix);
        return new RabbitTopology(properties);
    }
}
