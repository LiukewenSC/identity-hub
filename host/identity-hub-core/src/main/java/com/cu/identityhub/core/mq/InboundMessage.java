package com.cu.identityhub.core.mq;

/**
 * 入站消息：实现层投递给监听器的完整信封，包含消息 ID、主题、上下文与载荷。
 *
 * @param messageId 消息唯一标识，用于日志关联与消费幂等
 * @param topic     消息主题
 * @param context   发送方显式传入的上下文
 * @param payload   反序列化后的载荷
 * @param <T>       载荷类型
 * @author kewen
 * @since 2026-12-14
 */
public record InboundMessage<T>(String messageId, String topic, MessageContext context, T payload) {

    /**
     * 校验必填字段。
     *
     * @throws IllegalArgumentException 消息 ID、主题、上下文或载荷缺失时抛出
     */
    public InboundMessage {
        if (messageId == null || messageId.isBlank()) {
            throw new IllegalArgumentException("messageId is required");
        }
        TopicNames.requireValid(topic);
        if (context == null) {
            throw new IllegalArgumentException("context is required");
        }
        if (payload == null) {
            throw new IllegalArgumentException("payload is required");
        }
    }
}
