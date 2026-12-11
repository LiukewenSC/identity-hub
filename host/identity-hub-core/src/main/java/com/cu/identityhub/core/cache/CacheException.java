package com.cu.identityhub.core.cache;

import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.core.exception.IdentityHubException;

/**
 * 缓存操作异常：表示缓存不可用、容量已满或底层存储操作失败。
 * 对外统一为系统失败，原始消息只用于日志排障。
 *
 * @author kewen
 * @since 2026-12-08
 */
public class CacheException extends IdentityHubException {

    /**
     * 使用错误消息构造异常。
     *
     * @param message 仅供日志的错误消息
     */
    public CacheException(String message) {
        super(CacheErrors.CACHE_UNAVAILABLE, ErrorCategory.SYSTEM, message);
    }

    /**
     * 使用错误消息与原因构造异常。
     *
     * @param message 仅供日志的错误消息
     * @param cause   原始异常
     */
    public CacheException(String message, Throwable cause) {
        super(CacheErrors.CACHE_UNAVAILABLE, ErrorCategory.SYSTEM, message, cause);
    }
}
