package com.cu.identityhub.core.mq;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证消息上下文的必填字段、头复制与系统任务默认值。
 *
 * @author kewen
 * @since 2026-12-14
 */
class MessageContextTest {

    private static final Instant OCCURRED_AT = Instant.parse("2026-12-14T09:30:00Z");

    @Test
    void requiresOccurredAt() {
        assertThrows(IllegalArgumentException.class,
                () -> new MessageContext(null, "10001", "trace-1", Map.of()));
    }

    @Test
    void treatsNullHeadersAsEmpty() {
        MessageContext context = new MessageContext(OCCURRED_AT, null, null, null);

        assertEquals(Map.of(), context.headers());
    }

    @Test
    void copiesHeadersImmutably() {
        Map<String, String> headers = new HashMap<>();
        headers.put("source", "admin");

        MessageContext context = new MessageContext(OCCURRED_AT, null, null, headers);
        headers.put("changed", "true");

        assertEquals(Map.of("source", "admin"), context.headers());
        assertThrows(UnsupportedOperationException.class,
                () -> context.headers().put("other", "value"));
    }

    @Test
    void systemContextHasNoActorAndCurrentTime() {
        Instant before = Instant.now();
        MessageContext context = MessageContext.system();

        assertFalse(context.occurredAt().isBefore(before));
        assertTrue(context.actorId() == null);
        assertTrue(context.traceId() == null);
        assertEquals(Map.of(), context.headers());
    }
}
