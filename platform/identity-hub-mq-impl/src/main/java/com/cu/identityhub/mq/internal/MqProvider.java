package com.cu.identityhub.mq.internal;

/**
 * 消息实现类型。
 *
 * @author kewen
 * @since 2026-12-14
 */
public enum MqProvider {

    /** 进程内消息队列，仅用于开发、测试或单实例部署。 */
    INMEMORY,

    /** RabbitMQ，用于生产与多实例竞争消费。 */
    RABBITMQ
}
