package com.cu.identityhub.core.cache;

import com.cu.identityhub.core.exception.ErrorDefinition;

/**
 * 缓存基础设施的稳定错误定义。
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class CacheErrors {

    /** 缓存不可用或底层操作失败。 */
    public static final ErrorDefinition CACHE_UNAVAILABLE =
            new ErrorDefinition("CACHE_UNAVAILABLE", "Service temporarily unavailable");

    private CacheErrors() {
    }
}
