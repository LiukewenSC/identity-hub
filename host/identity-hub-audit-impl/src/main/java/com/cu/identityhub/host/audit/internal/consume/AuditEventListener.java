package com.cu.identityhub.host.audit.internal.consume;

import com.cu.identityhub.core.mq.InboundMessage;
import com.cu.identityhub.core.mq.MessageListener;
import com.cu.identityhub.host.audit.internal.AuditTopics;
import com.cu.identityhub.host.audit.internal.model.AuditEventPayload;
import com.cu.identityhub.host.audit.internal.repository.AuditRepository;

/**
 * 审计消息监听器：逐条幂等落库，存储瞬时故障抛出异常以触发 MQ 有界重试。
 *
 * @author kewen
 * @since 2026-12-14
 */
public class AuditEventListener implements MessageListener<AuditEventPayload> {

    /** 审计仓储。 */
    private final AuditRepository repository;

    /**
     * 创建监听器。
     *
     * @param repository 审计仓储
     */
    public AuditEventListener(AuditRepository repository) {
        this.repository = repository;
    }

    @Override
    public String topic() {
        return AuditTopics.EVENT_V1;
    }

    @Override
    public Class<AuditEventPayload> payloadType() {
        return AuditEventPayload.class;
    }

    @Override
    public void onMessage(InboundMessage<AuditEventPayload> message) {
        // 仓储实现按事件 ID 幂等；重复投递正常返回，仓储故障直接抛出交由 MQ 重试与死信处理。
        repository.save(message.payload());
    }
}
