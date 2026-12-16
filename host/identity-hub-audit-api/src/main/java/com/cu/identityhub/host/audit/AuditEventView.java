package com.cu.identityhub.host.audit;

import java.time.Instant;

/**
 * 审计事件只读视图：管理端列表与详情使用的业务读模型，不包含存储实现类型。
 *
 * @param eventId                事件 ID
 * @param occurredAt             事件发生时间
 * @param category               事件类别
 * @param action                 动作名
 * @param outcome                事件结果
 * @param actorType              操作者类型
 * @param actorId                操作者标识
 * @param actorName              操作者展示名快照
 * @param targetType             目标类型
 * @param targetId               目标标识
 * @param targetName             目标展示名快照
 * @param applicationInstanceId  应用实例业务标识
 * @param authnSourceInstanceId  认证源实例业务标识
 * @param loginStateId           登录态标识的掩码摘要（前 8 位 + … + 后 4 位，短值全掩码），原文不返回
 * @param traceId                认证追踪标识的掩码摘要（前 8 位 + … + 后 4 位，短值全掩码），原文不返回
 * @param ip                     客户端 IP
 * @param userAgent              User-Agent
 * @param requestPath            请求路径
 * @param resultCode             稳定结果码
 * @param detailJson             净化后的详情 JSON
 * @author kewen
 * @since 2026-12-14
 */
public record AuditEventView(
        long eventId,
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
}
