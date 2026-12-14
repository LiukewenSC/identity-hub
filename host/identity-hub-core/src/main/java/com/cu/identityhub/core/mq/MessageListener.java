package com.cu.identityhub.core.mq;

/**
 * 消息监听契约：由实现层在消费线程回调，业务代码不轮询、不接触确认机制。
 *
 * <p>同一主题在单个应用内只能注册一个监听器；需要并发时通过实现配置调整消费者
 * 线程数，而不是注册多个监听器。监听器正常返回表示处理成功，抛出异常表示处理
 * 失败，重试、死信或仅记录日志由实现决定。</p>
 *
 * @param <T> 载荷类型
 * @author kewen
 * @since 2026-12-14
 */
public interface MessageListener<T> {

    /**
     * 返回监听的主题。
     *
     * @return 已注册的主题；必须符合 {@link TopicNames#requireValid(String)} 的规则
     */
    String topic();

    /**
     * 返回载荷反序列化类型。
     *
     * @return 载荷类型
     */
    Class<T> payloadType();

    /**
     * 处理一条消息。
     *
     * @param message 入站消息，包含消息 ID、主题、上下文与载荷
     * @throws Exception 处理失败时抛出；实现据此决定重试、死信或记录日志
     */
    void onMessage(InboundMessage<T> message) throws Exception;
}
