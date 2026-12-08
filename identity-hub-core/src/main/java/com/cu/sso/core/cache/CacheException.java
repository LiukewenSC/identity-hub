package com.cu.sso.core.cache;

/**
 * 缓存操作异常：表示缓存不可用、容量已满或底层存储操作失败。
 *
 * @author kewen
 * @since 2026-12-08
 */
public class CacheException extends RuntimeException {

    /**
     * 使用错误消息构造异常。
     *
     * @param message 错误消息
     */
    public CacheException(String message) {
        super(message);
    }

    /**
     * 使用错误消息与原因构造异常。
     *
     * @param message 错误消息
     * @param cause 原始异常
     */
    public CacheException(String message, Throwable cause) {
        super(message, cause);
    }
}
