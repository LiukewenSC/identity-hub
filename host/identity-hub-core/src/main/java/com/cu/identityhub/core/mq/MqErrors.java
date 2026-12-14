package com.cu.identityhub.core.mq;

import com.cu.identityhub.core.exception.ErrorDefinition;

/**
 * 消息基础设施的稳定错误定义。
 *
 * @author kewen
 * @since 2026-12-14
 */
public final class MqErrors {

    /** 消息通道不可用、发送失败或实现内队列已满。 */
    public static final ErrorDefinition MQ_UNAVAILABLE =
            new ErrorDefinition("MQ_UNAVAILABLE", "Service temporarily unavailable");

    private MqErrors() {
    }
}
