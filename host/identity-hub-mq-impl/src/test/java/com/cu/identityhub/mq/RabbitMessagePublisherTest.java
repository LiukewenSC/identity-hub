package com.cu.identityhub.mq;

import com.cu.identityhub.core.mq.MessageContext;
import com.cu.identityhub.core.mq.MqException;
import com.cu.identityhub.core.mq.OutboundMessage;
import com.cu.identityhub.core.mq.PublishReceipt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 不可路由判定单测：用假 RabbitTemplate 复现 return 回调与 CorrelationData
 * 回填的两种到达路径，无需 RabbitMQ 容器。
 *
 * @author kewen
 * @since 2026-12-16
 */
class RabbitMessagePublisherTest {

    private static final String TOPIC = "audit.login.v1";

    /** 被测发布器所依赖的假模板。 */
    private RabbitTemplate template;

    /** 发布器构造时注册到模板的返回回调。 */
    private RabbitTemplate.ReturnsCallback returnsCallback;

    /** 被测发布器。 */
    private RabbitMessagePublisher publisher;

    /** 每例创建全新的假模板与发布器，避免状态串扰。 */
    @BeforeEach
    void setUp() {
        template = mock(RabbitTemplate.class);
        RabbitTopicRegistry registry = new RabbitTopicRegistry();
        registry.register(TOPIC);
        publisher = new RabbitMessagePublisher(
                template,
                new MqMessageCodec(new ObjectMapper(), 8192),
                new RabbitTopology(new MqProperties()),
                registry,
                Duration.ofSeconds(5));
        ArgumentCaptor<RabbitTemplate.ReturnsCallback> captor =
                ArgumentCaptor.forClass(RabbitTemplate.ReturnsCallback.class);
        verify(template).setReturnsCallback(captor.capture());
        returnsCallback = captor.getValue();
    }

    @Test
    void publishFailsWhenCorrelationDataReportsReturnedMessage() {
        stubSend(mode -> {
            mode.correlation.setReturned(mode.returned());
            mode.correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
        });

        assertThatThrownBy(() -> publish())
                .isInstanceOf(MqException.class)
                .hasMessageContaining(TOPIC);
    }

    @Test
    void publishFailsWhenOnlyReturnCallbackReportsReturnedMessage() {
        stubSend(mode -> {
            returnsCallback.returnedMessage(mode.returned());
            mode.correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
        });

        assertThatThrownBy(() -> publish())
                .isInstanceOf(MqException.class)
                .hasMessageContaining(TOPIC);
    }

    @Test
    void publishSucceedsWhenMessageIsRouted() {
        stubSend(mode -> mode.correlation.getFuture()
                .complete(new CorrelationData.Confirm(true, null)));

        PublishReceipt receipt = publish();

        assertThat(receipt.messageId()).isNotBlank();
    }

    @Test
    void publishFailsWhenBrokerNacks() {
        stubSend(mode -> mode.correlation.getFuture()
                .complete(new CorrelationData.Confirm(false, "nack-reason")));

        assertThatThrownBy(() -> publish())
                .isInstanceOf(MqException.class)
                .hasMessageContaining("nack-reason");
    }

    @Test
    void publishCanSucceedAgainAfterReturnedMessageFailure() {
        stubSend(mode -> {
            mode.correlation.setReturned(mode.returned());
            mode.correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
        });
        assertThatThrownBy(() -> publish()).isInstanceOf(MqException.class);

        stubSend(mode -> mode.correlation.getFuture()
                .complete(new CorrelationData.Confirm(true, null)));

        assertThat(publish().messageId()).isNotBlank();
    }

    /** 发送一条测试消息。 */
    private PublishReceipt publish() {
        return publisher.publish(new OutboundMessage(
                TOPIC, new Payload("value"), MessageContext.system()));
    }

    /** 设定假模板的发送行为：模拟 broker 的 confirm 与 return 到达路径。 */
    private void stubSend(SendBehavior behavior) {
        doAnswer(invocation -> {
            CorrelationData correlation = invocation.getArgument(3);
            Message sent = invocation.getArgument(2);
            behavior.run(new SendMode(correlation, sent));
            return null;
        }).when(template).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
    }

    /** 发送行为回调，按用例选择 confirm / return 的到达方式。 */
    @FunctionalInterface
    private interface SendBehavior {
        /** 执行本次发送的模拟行为。 */
        void run(SendMode mode);
    }

    /**
     * 单次发送的上下文：关联数据与已发送消息。
     *
     * @param correlation 本次发送的关联数据
     * @param sentMessage 已发送的 AMQP 消息
     */
    private record SendMode(CorrelationData correlation, Message sentMessage) {

        /** 构造不可路由返回消息，路由键即主题。 */
        ReturnedMessage returned() {
            return new ReturnedMessage(sentMessage, 312, "NO_ROUTE", "ih.mq.exchange", TOPIC);
        }
    }

    /** 测试载荷。 */
    private record Payload(String value) {
    }
}
