package com.cu.identityhub.mq;

import com.cu.identityhub.core.mq.InboundMessage;
import com.cu.identityhub.core.mq.MessageContext;
import com.cu.identityhub.core.mq.MqException;
import com.cu.identityhub.core.mq.OutboundMessage;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证 JSON 信封的往返保真、向后兼容、大小限制与序列化安全边界。
 *
 * @author kewen
 * @since 2026-12-14
 */
class MqMessageCodecTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final int MAX_BYTES = 8_192;

    private final MqMessageCodec codec = new MqMessageCodec(OBJECT_MAPPER, MAX_BYTES);

    @Test
    void roundTripsPayloadAndContext() {
        Payload payload = new Payload(
                "登录审计-✓", 3, Instant.parse("2026-12-14T09:30:00Z"), new Nested("inner"));
        MessageContext context = new MessageContext(
                Instant.parse("2026-12-14T09:31:00Z"), "10001", "trace-1", Map.of("source", "admin"));

        MqMessageCodec.EncodedMessage encoded =
                codec.encode(new OutboundMessage("audit.login.v1", payload, context));
        InboundMessage<Payload> decoded = codec.decode(encoded.body(), Payload.class);

        assertEquals(encoded.messageId(), decoded.messageId());
        assertEquals("audit.login.v1", decoded.topic());
        assertEquals(context, decoded.context());
        assertEquals(payload, decoded.payload());
    }

    @Test
    void ignoresUnknownPayloadFields() {
        String json = """
                {"messageId":"m-1","topic":"audit.login.v1",
                 "occurredAt":"2026-12-14T09:30:00Z","actorId":"10001","traceId":null,
                 "headers":{},"payload":{"name":"x","count":1,
                 "at":"2026-12-14T09:30:00Z","nested":{"value":"v"},"extra":"ignored"}}
                """;

        InboundMessage<Payload> decoded = codec.decode(
                json.getBytes(StandardCharsets.UTF_8), Payload.class);

        assertEquals("x", decoded.payload().name());
        assertEquals(1, decoded.payload().count());
        assertEquals("v", decoded.payload().nested().value());
    }

    @Test
    void rejectsOversizedMessage() {
        MqMessageCodec small = new MqMessageCodec(OBJECT_MAPPER, 64);
        OutboundMessage message = new OutboundMessage(
                "audit.login.v1",
                new Payload("x".repeat(200), 1, Instant.parse("2026-12-14T09:30:00Z"), new Nested("v")),
                MessageContext.system());

        assertThrows(MqException.class, () -> small.encode(message));
    }

    @Test
    void doesNotWriteJavaClassName() {
        MqMessageCodec.EncodedMessage encoded = codec.encode(new OutboundMessage(
                "audit.login.v1",
                new Payload("x", 1, Instant.parse("2026-12-14T09:30:00Z"), new Nested("v")),
                MessageContext.system()));

        String body = new String(encoded.body(), StandardCharsets.UTF_8);
        assertFalse(body.contains("__TypeId__"));
        assertFalse(body.contains("MqMessageCodecTest"));
        assertFalse(body.contains("com.cu.identityhub"));
    }

    @Test
    void rejectsNullBody() {
        assertThrows(MqException.class, () -> codec.decode(null, Payload.class));
    }

    @Test
    void rejectsEmptyBody() {
        assertThrows(MqException.class, () -> codec.decode(new byte[0], Payload.class));
    }

    @Test
    void rejectsOversizedBodyBeforeParsing() {
        MqMessageCodec small = new MqMessageCodec(OBJECT_MAPPER, 64);
        byte[] oversized = ("{\"payload\":\"" + "x".repeat(200) + "\"}")
                .getBytes(StandardCharsets.UTF_8);

        assertThrows(MqException.class, () -> small.decode(oversized, Payload.class));
    }

    @Test
    void acceptsBodyExactlyAtSizeLimitAndRejectsOneByteOver() {
        MqMessageCodec.EncodedMessage encoded = codec.encode(new OutboundMessage(
                "audit.login.v1",
                new Payload("x", 1, Instant.parse("2026-12-14T09:30:00Z"), new Nested("v")),
                MessageContext.system()));
        int limit = encoded.body().length;

        InboundMessage<Payload> decoded = new MqMessageCodec(OBJECT_MAPPER, limit)
                .decode(encoded.body(), Payload.class);
        assertEquals("x", decoded.payload().name());
        assertThrows(MqException.class,
                () -> new MqMessageCodec(OBJECT_MAPPER, limit - 1).decode(encoded.body(), Payload.class));
    }

    @Test
    void rejectsMalformedMessage() {
        assertThrows(MqException.class,
                () -> codec.decode("{".getBytes(StandardCharsets.UTF_8), Payload.class));
    }

    @Test
    void rejectsMissingPayload() {
        String json = """
                {"messageId":"m-1","topic":"audit.login.v1",
                 "occurredAt":"2026-12-14T09:30:00Z","headers":{},"payload":null}
                """;

        assertThrows(MqException.class,
                () -> codec.decode(json.getBytes(StandardCharsets.UTF_8), Payload.class));
    }

    @Test
    void rejectsMissingEnvelopeField() {
        String json = """
                {"topic":"audit.login.v1","occurredAt":"2026-12-14T09:30:00Z",
                 "headers":{},"payload":{"name":"x","count":1,
                 "at":"2026-12-14T09:30:00Z","nested":{"value":"v"}}}
                """;

        assertThrows(MqException.class,
                () -> codec.decode(json.getBytes(StandardCharsets.UTF_8), Payload.class));
    }

    @Test
    void returnsIndependentPayloadInstances() {
        MqMessageCodec.EncodedMessage encoded = codec.encode(new OutboundMessage(
                "audit.login.v1",
                new Payload("x", 1, Instant.parse("2026-12-14T09:30:00Z"), new Nested("v")),
                MessageContext.system()));

        Payload first = codec.decode(encoded.body(), Payload.class).payload();
        Payload second = codec.decode(encoded.body(), Payload.class).payload();

        assertNotSame(first, second);
        assertTrue(first.equals(second));
    }

    /** 嵌套载荷。 */
    record Nested(String value) {
    }

    /** 测试载荷。 */
    record Payload(String name, int count, Instant at, Nested nested) {
    }
}
