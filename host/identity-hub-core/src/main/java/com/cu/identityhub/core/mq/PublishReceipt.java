package com.cu.identityhub.core.mq;

import java.time.Instant;

/**
 * 发布回执：发送成功后返回的消息标识与接收时间，用于日志关联与消费幂等。
 *
 * @param messageId  消息唯一标识
 * @param acceptedAt 实现接收该消息的时间
 * @author kewen
 * @since 2026-12-14
 */
public record PublishReceipt(String messageId, Instant acceptedAt) {

    /**
     * 校验必填字段。
     *
     * @throws IllegalArgumentException 消息 ID 或接收时间缺失时抛出
     */
    public PublishReceipt {
        if (messageId == null || messageId.isBlank()) {
            throw new IllegalArgumentException("messageId is required");
        }
        if (acceptedAt == null) {
            throw new IllegalArgumentException("acceptedAt is required");
        }
    }
}
