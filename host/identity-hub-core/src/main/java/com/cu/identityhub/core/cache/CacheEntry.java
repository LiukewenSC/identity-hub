package com.cu.identityhub.core.cache;

/**
 * 缓存条目：缓存值与写入时生成的 revision。
 *
 * @param value 缓存值
 * @param revision 条目版本，用于乐观并发控制
 * @param <T> 值类型
 * @author kewen
 * @since 2026-12-08
 */
public record CacheEntry<T>(T value, String revision) {
}
