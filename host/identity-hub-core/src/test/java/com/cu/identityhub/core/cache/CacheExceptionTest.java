package com.cu.identityhub.core.cache;

import com.cu.identityhub.core.exception.ErrorCategory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 验证缓存异常携带稳定的对外错误定义与系统失败分类。
 *
 * @author kewen
 * @since 2026-12-09
 */
class CacheExceptionTest {

    @Test
    void exposesStableCodeAndSystemCategory() {
        CacheException exception = new CacheException("redis connection refused");

        assertEquals("CACHE_UNAVAILABLE", exception.getCode());
        assertEquals(ErrorCategory.SYSTEM, exception.getCategory());
        assertEquals("Service temporarily unavailable", exception.getPublicMessage());
        assertEquals("redis connection refused", exception.getMessage());
    }
}
