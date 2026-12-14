package com.cu.identityhub.core.mq;

import java.time.Instant;
import java.util.Map;

/**
 * 消息上下文：异步消费时仍然需要的事件发生时间、操作者与追踪信息。
 *
 * <p>这些字段必须由发送方显式传入；实现不得读取线程本地、请求作用域或安全
 * 上下文。{@code headers} 用于少量跨切面字符串，不承载业务载荷。</p>
 *
 * @param occurredAt 事件发生时间
 * @param actorId    触发操作的人员标识；系统任务为 null
 * @param traceId    追踪标识，可为 null
 * @param headers    自定义头，缺省为空 Map
 * @author kewen
 * @since 2026-12-14
 */
public record MessageContext(
        Instant occurredAt,
        String actorId,
        String traceId,
        Map<String, String> headers) {

    /**
     * 校验必填字段并复制自定义头。
     *
     * @throws IllegalArgumentException 发生时间缺失时抛出
     * @throws NullPointerException     自定义头包含 null 键或值时抛出
     */
    public MessageContext {
        if (occurredAt == null) {
            throw new IllegalArgumentException("occurredAt is required");
        }
        headers = headers == null ? Map.of() : Map.copyOf(headers);
    }

    /**
     * 创建系统任务上下文：发生时间为当前时刻，无操作者与追踪标识。
     *
     * @return 系统任务上下文
     */
    public static MessageContext system() {
        return new MessageContext(Instant.now(), null, null, Map.of());
    }
}
