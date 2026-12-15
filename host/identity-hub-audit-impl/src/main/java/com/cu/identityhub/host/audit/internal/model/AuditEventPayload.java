package com.cu.identityhub.host.audit.internal.model;

import com.cu.identityhub.host.audit.AuditActorType;
import com.cu.identityhub.host.audit.AuditCategory;
import com.cu.identityhub.host.audit.AuditOutcome;

/**
 * 审计事件消息载荷：净化后的不可变事件，由 MQ 编解码器序列化为 JSON。
 *
 * @param eventId                事件 ID，持久化主键与幂等键
 * @param occurredAt             事件发生时间，epoch 毫秒
 * @param category               事件类别
 * @param action                 动作名
 * @param outcome                事件结果
 * @param actorType              操作者类型
 * @param actorId                操作者标识
 * @param actorName              操作者展示名
 * @param targetType             目标类型
 * @param targetId               目标标识
 * @param targetName             目标展示名
 * @param applicationInstanceId  应用实例业务标识
 * @param authnSourceInstanceId  认证源实例业务标识
 * @param loginStateId           登录态标识
 * @param traceId                认证追踪标识
 * @param ip                     客户端 IP
 * @param userAgent              User-Agent
 * @param requestPath            请求路径
 * @param resultCode             稳定结果码
 * @param detailJson             净化后的详情 JSON
 * @author kewen
 * @since 2026-12-14
 */
public record AuditEventPayload(
        long eventId,
        long occurredAt,
        AuditCategory category,
        String action,
        AuditOutcome outcome,
        AuditActorType actorType,
        String actorId,
        String actorName,
        String targetType,
        String targetId,
        String targetName,
        String applicationInstanceId,
        String authnSourceInstanceId,
        String loginStateId,
        String traceId,
        String ip,
        String userAgent,
        String requestPath,
        String resultCode,
        String detailJson) {

    /**
     * 校验必填字段。
     *
     * @throws IllegalArgumentException 事件 ID、类别、动作或结果非法时抛出
     */
    public AuditEventPayload {
        if (eventId <= 0) {
            throw new IllegalArgumentException("eventId must be positive");
        }
        if (occurredAt <= 0) {
            throw new IllegalArgumentException("occurredAt must be positive");
        }
        if (category == null || action == null || action.isBlank() || outcome == null) {
            throw new IllegalArgumentException("category, action and outcome are required");
        }
        if (actorType == null) {
            throw new IllegalArgumentException("actorType is required");
        }
        detailJson = detailJson == null ? "{}" : detailJson;
    }
}
