package com.cu.identityhub.cache.internal;

/**
 * 缓存实现类型。
 *
 * @author kewen
 * @since 2026-12-08
 */
public enum CacheProvider {

    /** 进程内缓存，仅用于开发、测试或单实例运行。 */
    MEMORY,

    /** Redis 缓存，用于生产多实例共享。 */
    REDIS
}
