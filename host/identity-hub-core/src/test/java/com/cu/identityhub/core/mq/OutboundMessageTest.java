package com.cu.identityhub.core.mq;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 验证待发送消息的主题、载荷与上下文必填约束。
 *
 * @author kewen
 * @since 2026-12-14
 */
class OutboundMessageTest {

    private static final MessageContext CONTEXT =
            new MessageContext(Instant.parse("2026-12-14T09:30:00Z"), "10001", "trace-1", null);

    @Test
    void acceptsValidMessage() {
        OutboundMessage message = new OutboundMessage("audit.login.v1", "payload", CONTEXT);

        assertEquals("audit.login.v1", message.topic());
        assertEquals("payload", message.payload());
        assertEquals(CONTEXT, message.context());
    }

    @Test
    void rejectsInvalidTopic() {
        assertThrows(IllegalArgumentException.class,
                () -> new OutboundMessage("audit.login", "payload", CONTEXT));
    }

    @Test
    void rejectsNullPayload() {
        assertThrows(IllegalArgumentException.class,
                () -> new OutboundMessage("audit.login.v1", null, CONTEXT));
    }

    @Test
    void rejectsNullContext() {
        assertThrows(IllegalArgumentException.class,
                () -> new OutboundMessage("audit.login.v1", "payload", null));
    }
}
