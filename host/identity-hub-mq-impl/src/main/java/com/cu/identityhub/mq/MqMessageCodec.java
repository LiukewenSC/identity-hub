package com.cu.identityhub.mq;

import com.cu.identityhub.core.mq.InboundMessage;
import com.cu.identityhub.core.mq.MessageContext;
import com.cu.identityhub.core.mq.MqException;
import com.cu.identityhub.core.mq.OutboundMessage;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * 消息编解码：把出站消息写为 JSON 信封，并按消费方声明类型还原入站消息。
 *
 * <p>信封只包含协议字段与业务载荷，不写入 Java 类名；反序列化忽略未知字段，
 * 允许生产者先行升级。内存与 RabbitMQ 实现共用本类，保证序列化行为一致。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
final class MqMessageCodec {

    /** JSON 序列化器；使用副本关闭未知字段失败，不影响全局配置。 */
    private final ObjectMapper objectMapper;

    /** 序列化后允许的最大字节数。 */
    private final int maxPayloadBytes;

    /**
     * 创建编解码器。
     *
     * @param baseMapper       应用共享的 JSON 序列化器
     * @param maxPayloadBytes  序列化后允许的最大字节数
     * @throws IllegalArgumentException 大小上限不是正数时抛出
     */
    MqMessageCodec(ObjectMapper baseMapper, int maxPayloadBytes) {
        if (maxPayloadBytes <= 0) {
            throw new IllegalArgumentException("maxPayloadBytes must be positive");
        }
        this.objectMapper = baseMapper.rebuild()
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                .build();
        this.maxPayloadBytes = maxPayloadBytes;
    }

    /**
     * 编码一条出站消息并生成消息 ID。
     *
     * @param message 出站消息
     * @return 消息 ID 与可直接投递的 JSON 字节
     * @throws MqException 载荷无法序列化或超过大小上限时抛出
     */
    EncodedMessage encode(OutboundMessage message) {
        String messageId = UUID.randomUUID().toString();
        try {
            JsonNode payload = objectMapper.valueToTree(message.payload());
            Envelope envelope = new Envelope(
                    messageId,
                    message.topic(),
                    message.context().occurredAt(),
                    message.context().actorId(),
                    message.context().traceId(),
                    message.context().headers(),
                    payload);
            byte[] body = objectMapper.writeValueAsBytes(envelope);
            if (body.length > maxPayloadBytes) {
                throw new MqException("Message exceeds maximum size: " + body.length);
            }
            return new EncodedMessage(messageId, body);
        } catch (JacksonException e) {
            throw new MqException("Failed to serialize message", e);
        } catch (IllegalArgumentException e) {
            throw new MqException("Failed to serialize message", e);
        }
    }

    /**
     * 解码消息体并按消费方类型绑定载荷。
     *
     * @param body        消息体
     * @param payloadType 消费方声明的载荷类型
     * @param <T>         载荷类型
     * @return 入站消息
     * @throws MqException 消息体为空、超过大小上限、损坏、信封缺字段或载荷无法反序列化时抛出
     */
    <T> InboundMessage<T> decode(byte[] body, Class<T> payloadType) {
        // 入口先校验空与大小：毒丸消息在解析前拒绝，避免超大载荷先被完整解析
        // 才发现超限，也避免空体被 Jackson 误报为普通解析失败而掩盖投递问题。
        if (body == null || body.length == 0) {
            throw new MqException("Message body is missing");
        }
        if (body.length > maxPayloadBytes) {
            throw new MqException("Message exceeds maximum size: " + body.length);
        }
        try {
            Envelope envelope = objectMapper.readValue(body, Envelope.class);
            if (envelope == null) {
                throw new MqException("Message envelope is missing");
            }
            if (envelope.payload() == null) {
                throw new MqException("Message payload is missing");
            }
            T payload = objectMapper.treeToValue(envelope.payload(), payloadType);
            if (payload == null) {
                throw new MqException("Message payload is empty");
            }
            MessageContext context = new MessageContext(
                    envelope.occurredAt(),
                    envelope.actorId(),
                    envelope.traceId(),
                    envelope.headers());
            return new InboundMessage<>(
                    envelope.messageId(),
                    envelope.topic(),
                    context,
                    payload);
        } catch (JacksonException e) {
            throw new MqException("Failed to deserialize message", e);
        } catch (IllegalArgumentException e) {
            throw new MqException("Invalid message envelope", e);
        } catch (NullPointerException e) {
            // headers 含 null 键/值时 Map.copyOf 抛 NPE，须译为契约异常而非逃逸原始 NPE（DLQ 分流依赖异常类型）。
            throw new MqException("Invalid message envelope", e);
        }
    }

    /**
     * 编码结果：消息 ID 与可直接投递的 JSON 字节。
     *
     * @param messageId 消息唯一标识
     * @param body      序列化后的信封
     */
    record EncodedMessage(String messageId, byte[] body) {
    }

    /**
     * JSON 信封：协议字段与保留为树的业务载荷。
     *
     * @param messageId  消息唯一标识
     * @param topic      消息主题
     * @param occurredAt 事件发生时间
     * @param actorId    操作者标识
     * @param traceId    追踪标识
     * @param headers    自定义头
     * @param payload    业务载荷
     */
    record Envelope(
            String messageId,
            String topic,
            Instant occurredAt,
            String actorId,
            String traceId,
            Map<String, String> headers,
            JsonNode payload) {
    }
}
