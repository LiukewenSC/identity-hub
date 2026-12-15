package com.cu.identityhub.admin.audit.dto;

import com.cu.identityhub.core.json.JsonLongString;
import com.cu.identityhub.host.audit.AuditActorType;
import com.cu.identityhub.host.audit.AuditCategory;
import com.cu.identityhub.host.audit.AuditEventView;
import com.cu.identityhub.host.audit.AuditOutcome;

import java.time.Instant;

/**
 * 审计详情响应：在列表字段之外补充客户端信息与净化后的详情 JSON。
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
 * @param userAgent              User-Agent
 * @param requestPath            请求路径
 * @param resultCode             稳定结果码
 * @param detailJson             净化后的详情 JSON
 * @author kewen
 * @since 2026-12-14
 */
public record AuditEventDetailResp(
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
        String userAgent,
        String requestPath,
        String resultCode,
        String detailJson) {

    /**
     * 从读模型映射详情。
     *
     * @param view 审计事件视图
     * @return 详情响应
     */
    public static AuditEventDetailResp from(AuditEventView view) {
        return new AuditEventDetailResp(view.eventId(), view.occurredAt(), view.category(),
                view.action(), view.outcome(), view.actorType(), view.actorId(), view.actorName(),
                view.targetType(), view.targetId(), view.targetName(), view.applicationInstanceId(),
                view.authnSourceInstanceId(), view.loginStateId(), view.traceId(), view.ip(),
                view.userAgent(), view.requestPath(), view.resultCode(), view.detailJson());
    }
}
