package com.cu.identityhub.mq.internal;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;

/**
 * RabbitMQ 拓扑命名：按主题生成交换机、队列与死信队列名称。
 *
 * <p>名称是发送方、消费方与运维之间的稳定契约；修改前缀等同于迁移。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
final class RabbitTopology {

    /** 名称前缀。 */
    private final String prefix;

    /** 业务交换机。 */
    private final DirectExchange exchange;

    /** 死信交换机。 */
    private final DirectExchange deadLetterExchange;

    /**
     * 创建拓扑命名。
     *
     * @param properties 消息配置
     * @throws IllegalArgumentException 前缀为空或包含空白字符时抛出
     */
    RabbitTopology(MqProperties properties) {
        String value = properties.getTopicPrefix();
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("topicPrefix is required");
        }
        if (value.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException("topicPrefix must not contain whitespace");
        }
        this.prefix = value;
        this.exchange = new DirectExchange(exchangeName(), true, false);
        this.deadLetterExchange = new DirectExchange(deadLetterExchangeName(), true, false);
    }

    /**
     * 返回业务交换机名称。
     *
     * @return 业务交换机名称
     */
    String exchangeName() {
        return prefix + ".exchange";
    }

    /**
     * 返回死信交换机名称。
     *
     * @return 死信交换机名称
     */
    String deadLetterExchangeName() {
        return prefix + ".dlx";
    }

    /**
     * 返回主题队列名称。
     *
     * @param topic 消息主题
     * @return 队列名称
     */
    String queueName(String topic) {
        return prefix + "." + topic + ".q";
    }

    /**
     * 返回主题死信队列名称。
     *
     * @param topic 消息主题
     * @return 死信队列名称
     */
    String deadLetterQueueName(String topic) {
        return prefix + "." + topic + ".dlq";
    }

    /**
     * 返回死信路由键。
     *
     * @param topic 消息主题
     * @return 死信路由键
     */
    String deadLetterRoutingKey(String topic) {
        return topic + ".dead";
    }

    /**
     * 返回业务交换机。
     *
     * @return 业务交换机
     */
    DirectExchange exchange() {
        return exchange;
    }

    /**
     * 返回死信交换机。
     *
     * @return 死信交换机
     */
    DirectExchange deadLetterExchange() {
        return deadLetterExchange;
    }

    /**
     * 创建主题队列：持久化，并绑定死信交换机与路由键。
     *
     * @param topic 消息主题
     * @return 队列声明
     */
    Queue queue(String topic) {
        return QueueBuilder.durable(queueName(topic))
                .deadLetterExchange(deadLetterExchangeName())
                .deadLetterRoutingKey(deadLetterRoutingKey(topic))
                .build();
    }

    /**
     * 创建主题死信队列。
     *
     * @param topic 消息主题
     * @return 死信队列声明
     */
    Queue deadLetterQueue(String topic) {
        return QueueBuilder.durable(deadLetterQueueName(topic)).build();
    }

    /**
     * 创建业务绑定。
     *
     * @param topic 消息主题
     * @return 队列到业务交换机的绑定
     */
    Binding binding(String topic) {
        return BindingBuilder.bind(queue(topic)).to(exchange).with(topic);
    }

    /**
     * 创建死信绑定。
     *
     * @param topic 消息主题
     * @return 死信队列到死信交换机的绑定
     */
    Binding deadLetterBinding(String topic) {
        return BindingBuilder.bind(deadLetterQueue(topic))
                .to(deadLetterExchange)
                .with(deadLetterRoutingKey(topic));
    }
}
