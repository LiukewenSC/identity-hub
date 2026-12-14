package com.cu.identityhub.core.mq;

import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.core.exception.IdentityHubException;

/**
 * 消息操作异常：表示消息通道不可用、确认失败、序列化失败或实现内队列已满。
 * 对外统一为系统失败，原始消息只用于日志排障。
 *
 * @author kewen
 * @since 2026-12-14
 */
public class MqException extends IdentityHubException {

    /**
     * 使用错误消息构造异常。
     *
     * @param message 仅供日志的错误消息
     */
    public MqException(String message) {
        super(MqErrors.MQ_UNAVAILABLE, ErrorCategory.SYSTEM, message);
    }

    /**
     * 使用错误消息与原因构造异常。
     *
     * @param message 仅供日志的错误消息
     * @param cause   原始异常
     */
    public MqException(String message, Throwable cause) {
        super(MqErrors.MQ_UNAVAILABLE, ErrorCategory.SYSTEM, message, cause);
    }
}
