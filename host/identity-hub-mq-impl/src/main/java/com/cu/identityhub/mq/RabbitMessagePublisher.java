package com.cu.identityhub.mq;

import com.cu.identityhub.core.mq.MessagePublisher;
import com.cu.identityhub.core.mq.MqException;
import com.cu.identityhub.core.mq.OutboundMessage;
import com.cu.identityhub.core.mq.PublishReceipt;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;

/**
 * RabbitMQ 发送实现：持久化消息、publisher confirm 与 mandatory 返回。
 *
 * <p>发送等待 broker 确认；nack、确认超时或消息无法路由时抛出 {@link MqException}。
 * 不参与调用方事务、不自动重试，重复投递由消费方幂等处理。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
final class RabbitMessagePublisher implements MessagePublisher {

    /** 发送日志；只记录主题、messageId 与异常，不记录消息体。 */
    private static final Logger log = LoggerFactory.getLogger(RabbitMessagePublisher.class);

    /** Rabbit 模板。 */
    private final RabbitTemplate template;

    /** 编解码器。 */
    private final MqMessageCodec codec;

    /** 拓扑命名。 */
    private final RabbitTopology topology;

    /** 已声明主题注册表。 */
    private final RabbitTopicRegistry topicRegistry;

    /** 确认等待超时。 */
    private final Duration confirmTimeout;

    /** 等待返回结果的发送者，按 messageId 关联。 */
    private final Map<String, ReturnState> returnStates = new ConcurrentHashMap<>();

    /**
     * 创建发送实现并开启 mandatory 返回处理。
     *
     * @param template       Rabbit 模板
     * @param codec          编解码器
     * @param topology       拓扑命名
     * @param topicRegistry  已声明主题注册表
     * @param confirmTimeout 确认等待超时
     */
    RabbitMessagePublisher(RabbitTemplate template, MqMessageCodec codec,
                           RabbitTopology topology, RabbitTopicRegistry topicRegistry,
                           Duration confirmTimeout) {
        if (confirmTimeout == null || confirmTimeout.isNegative() || confirmTimeout.isZero()) {
            throw new IllegalArgumentException("publishConfirmTimeout must be positive");
        }
        this.template = template;
        this.codec = codec;
        this.topology = topology;
        this.topicRegistry = topicRegistry;
        this.confirmTimeout = confirmTimeout;
        template.setMandatory(true);
        template.setReturnsCallback(this::onReturned);
    }

    @Override
    public PublishReceipt publish(OutboundMessage message) {
        if (!topicRegistry.isRegistered(message.topic())) {
            throw new MqException("No queue declared for topic: " + message.topic());
        }
        MqMessageCodec.EncodedMessage encoded = codec.encode(message);
        ReturnState returnState = new ReturnState();
        returnStates.put(encoded.messageId(), returnState);
        try {
            Message amqpMessage = toAmqpMessage(message, encoded);
            CorrelationData correlation = new CorrelationData(encoded.messageId());
            template.send(topology.exchangeName(), message.topic(), amqpMessage, correlation);
            CorrelationData.Confirm confirm = correlation.getFuture()
                    .get(confirmTimeout.toMillis(), TimeUnit.MILLISECONDS);
            if (!confirm.isAck()) {
                throw new MqException("RabbitMQ rejected message: " + confirm.getReason());
            }
            // 判定顺序：CorrelationData 回填的 returned 是 Spring 在 return 回调时
            // 写入的权威来源，优先于本地 ReturnState；两者都缺失才视为已路由。
            // 同一连接上 return 通常先于 ack 到达，前两步即可覆盖常见重排。
            ReturnedMessage returned = correlation.getReturned();
            if (returned == null) {
                returned = returnState.returned();
            }
            if (returned != null) {
                throw new MqException("RabbitMQ returned unroutable message: "
                        + returned.getRoutingKey());
            }
            return new PublishReceipt(encoded.messageId(), Instant.now());
        } catch (TimeoutException e) {
            throw new MqException("Timed out waiting for RabbitMQ publisher confirm", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MqException("Interrupted while waiting for RabbitMQ publisher confirm", e);
        } catch (ExecutionException e) {
            throw new MqException("RabbitMQ publisher confirm failed",
                    e.getCause() == null ? e : e.getCause());
        } catch (AmqpException e) {
            throw new MqException("Failed to send message to RabbitMQ", e);
        } finally {
            // 状态只在此处移除：回调里先移除会与发送线程的判定竞态，导致不可路由误报成功。
            returnStates.remove(encoded.messageId());
        }
    }

    /** 构造 AMQP 消息：持久化、JSON 内容与消息 ID。 */
    private Message toAmqpMessage(OutboundMessage message, MqMessageCodec.EncodedMessage encoded) {
        MessageProperties properties = new MessageProperties();
        properties.setMessageId(encoded.messageId());
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        properties.setTimestamp(Date.from(message.context().occurredAt()));
        return new Message(encoded.body(), properties);
    }

    /** 处理 broker 返回的不可路由消息；只在发送线程等待期间关联。 */
    private void onReturned(ReturnedMessage returned) {
        Message message = returned.getMessage();
        String messageId = message == null
                ? null
                : message.getMessageProperties().getMessageId();
        // 只标记不移除：移除统一留给发送线程判定完成后的 finally，否则回调先
        // 移除状态会让发送线程查不到返回结果（竞态主因）。
        ReturnState state = messageId == null ? null : returnStates.get(messageId);
        if (state == null) {
            // return 极端晚于判定与移除时落入此处，是最后防线；发布方应以消费侧对账兜底。
            log.warn("RabbitMQ returned an untracked message: exchange={}, routingKey={}, messageId={}",
                    returned.getExchange(), returned.getRoutingKey(), messageId);
            return;
        }
        state.markReturned(returned);
    }

    /**
     * 单次发送的返回状态：broker 的 basic.return 与 publisher confirm 可能来自不同回调。
     *
     * @author kewen
     * @since 2026-12-14
     */
    private static final class ReturnState {

        /** broker 返回的消息；null 表示已正常路由。 */
        private final AtomicReference<ReturnedMessage> returned = new AtomicReference<>();

        /** 记录 broker 返回消息。 */
        private void markReturned(ReturnedMessage message) {
            returned.compareAndSet(null, message);
        }

        /** 返回 broker 返回消息；null 表示未返回。 */
        private ReturnedMessage returned() {
            return returned.get();
        }
    }
}
