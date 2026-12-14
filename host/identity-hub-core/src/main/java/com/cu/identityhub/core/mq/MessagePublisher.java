package com.cu.identityhub.core.mq;

/**
 * 统一消息发送入口：向指定主题投递一条消息，并返回可关联的发布回执。
 *
 * <p>发送不参与调用方事务，不保证顺序，也不对消费结果做承诺。实现可能因 broker
 * 不可用、确认超时或进程内队列已满而抛出 {@link MqException}；调用方自行决定
 * 向上传播、吞掉或补偿。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
@FunctionalInterface
public interface MessagePublisher {

    /**
     * 向消息主题发布一条消息。
     *
     * @param message 消息主题、载荷与显式上下文
     * @return 发布回执，包含消息 ID 与接收时间
     * @throws MqException             发送失败、确认超时或实现内队列已满时抛出
     * @throws IllegalArgumentException 主题非法、载荷为空或上下文缺失时抛出
     */
    PublishReceipt publish(OutboundMessage message);
}
