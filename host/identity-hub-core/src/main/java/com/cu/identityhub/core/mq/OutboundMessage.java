package com.cu.identityhub.core.mq;

/**
 * 待发送消息：主题、载荷与显式上下文。上下文必须由调用方传入，
 * 实现不得从线程本地或请求作用域补齐。
 *
 * @param topic   消息主题，需符合 {@link TopicNames#requireValid(String)}
 * @param payload 消息载荷，必须可由实现序列化为 JSON
 * @param context 消息上下文，包含发生时间、操作者、追踪标识与自定义头
 * @author kewen
 * @since 2026-12-14
 */
public record OutboundMessage(String topic, Object payload, MessageContext context) {

    /**
     * 校验必填字段。
     *
     * @throws IllegalArgumentException 主题非法、载荷为空或上下文缺失时抛出
     */
    public OutboundMessage {
        TopicNames.requireValid(topic);
        if (payload == null) {
            throw new IllegalArgumentException("payload is required");
        }
        if (context == null) {
            throw new IllegalArgumentException("context is required");
        }
    }
}
