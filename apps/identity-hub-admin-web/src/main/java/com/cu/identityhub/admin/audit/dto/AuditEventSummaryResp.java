package com.cu.identityhub.admin.audit.dto;

import com.cu.identityhub.core.json.JsonLongString;
import com.cu.identityhub.host.audit.AuditActorType;
import com.cu.identityhub.host.audit.AuditCategory;
import com.cu.identityhub.host.audit.AuditEventView;
import com.cu.identityhub.host.audit.AuditOutcome;

import java.time.Instant;

/**
 * 审计列表项响应：只包含列表展示所需字段，不含详情与请求原始信息。
 *
 * @param eventId                事件 ID
 * @param occurredAt             事件发生时间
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
 * @param resultCode             稳定结果码
 * @author kewen
 * @since 2026-12-14
 */
public record AuditEventSummaryResp(
        @JsonLongString long eventId,
        Instant occurredAt,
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
        String resultCode) {

    /**
     * 从读模型映射列表项。
     *
     * @param view 审计事件视图
     * @return 列表项响应
     */
    public static AuditEventSummaryResp from(AuditEventView view) {
        return new AuditEventSummaryResp(view.eventId(), view.occurredAt(), view.category(),
                view.action(), view.outcome(), view.actorType(), view.actorId(), view.actorName(),
                view.targetType(), view.targetId(), view.targetName(), view.applicationInstanceId(),
                view.authnSourceInstanceId(), view.loginStateId(), view.traceId(), view.ip(),
                view.resultCode());
    }
}
