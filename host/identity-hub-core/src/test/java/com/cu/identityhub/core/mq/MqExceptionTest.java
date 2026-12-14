package com.cu.identityhub.core.mq;

import com.cu.identityhub.core.exception.ErrorCategory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 验证消息异常携带稳定的对外错误定义与系统失败分类。
 *
 * @author kewen
 * @since 2026-12-14
 */
class MqExceptionTest {

    @Test
    void exposesStableCodeAndSystemCategory() {
        MqException exception = new MqException("broker connection refused");

        assertEquals("MQ_UNAVAILABLE", exception.getCode());
        assertEquals(ErrorCategory.SYSTEM, exception.getCategory());
        assertEquals("Service temporarily unavailable", exception.getPublicMessage());
        assertEquals("broker connection refused", exception.getMessage());
    }
}
