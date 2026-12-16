package com.cu.identityhub.host.audit.internal.repository;

import com.cu.identityhub.host.audit.internal.model.AuditEventPayload;

/**
 * Elasticsearch 审计文档：与审计事件载荷一一对应的存储形状，只在 ES 持久化层使用。
 *
 * <p>枚举字段以名称字符串存取（category/outcome/actorType），保证与 MySQL 实现的落库取值一致；
 * 详情 JSON 原文同时作为全文检索字段与详情还原来源，不另存副本。</p>
 *
 * @author kewen
 * @since 2026-12-16
 */
public class ElasticsearchAuditDocument {

    /** 事件 ID，同时作为 ES 文档 ID 与幂等键。 */
    private long eventId;

    /** 事件发生时间，epoch 毫秒。 */
    private long occurredAt;

    /** 事件类别名称。 */
    private String category;

    /** 动作名。 */
    private String action;

    /** 事件结果名称。 */
    private String outcome;

    /** 操作者类型名称。 */
    private String actorType;

    /** 操作者标识。 */
    private String actorId;

    /** 操作者展示名。 */
    private String actorName;

    /** 目标类型。 */
    private String targetType;

    /** 目标标识。 */
    private String targetId;

    /** 目标展示名。 */
    private String targetName;

    /** 应用实例业务标识。 */
    private String applicationInstanceId;

    /** 认证源实例业务标识。 */
    private String authnSourceInstanceId;

    /** 登录态标识。 */
    private String loginStateId;

    /** 认证追踪标识。 */
    private String traceId;

    /** 客户端 IP。 */
    private String ip;

    /** User-Agent。 */
    private String userAgent;

    /** 请求路径。 */
    private String requestPath;

    /** 稳定结果码。 */
    private String resultCode;

    /** 净化后的详情 JSON；同时是全文检索字段。 */
    private String detailJson;

    /**
     * 从审计事件载荷构建 ES 文档。
     *
     * @param event 审计事件载荷
     * @return ES 文档
     */
    public static ElasticsearchAuditDocument from(AuditEventPayload event) {
        ElasticsearchAuditDocument doc = new ElasticsearchAuditDocument();
        doc.eventId = event.eventId();
        doc.occurredAt = event.occurredAt();
        doc.category = event.category().name();
        doc.action = event.action();
        doc.outcome = event.outcome().name();
        doc.actorType = event.actorType().name();
        doc.actorId = event.actorId();
        doc.actorName = event.actorName();
        doc.targetType = event.targetType();
        doc.targetId = event.targetId();
        doc.targetName = event.targetName();
        doc.applicationInstanceId = event.applicationInstanceId();
        doc.authnSourceInstanceId = event.authnSourceInstanceId();
        doc.loginStateId = event.loginStateId();
        doc.traceId = event.traceId();
        doc.ip = event.ip();
        doc.userAgent = event.userAgent();
        doc.requestPath = event.requestPath();
        doc.resultCode = event.resultCode();
        doc.detailJson = event.detailJson();
        return doc;
    }

    public long getEventId() {
        return eventId;
    }

    public void setEventId(long eventId) {
        this.eventId = eventId;
    }

    public long getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(long occurredAt) {
        this.occurredAt = occurredAt;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public String getOutcome() {
        return outcome;
    }

    public void setOutcome(String outcome) {
        this.outcome = outcome;
    }

    public String getActorType() {
        return actorType;
    }

    public void setActorType(String actorType) {
        this.actorType = actorType;
    }

    public String getActorId() {
        return actorId;
    }

    public void setActorId(String actorId) {
        this.actorId = actorId;
    }

    public String getActorName() {
        return actorName;
    }

    public void setActorName(String actorName) {
        this.actorName = actorName;
    }

    public String getTargetType() {
        return targetType;
    }

    public void setTargetType(String targetType) {
        this.targetType = targetType;
    }

    public String getTargetId() {
        return targetId;
    }

    public void setTargetId(String targetId) {
        this.targetId = targetId;
    }

    public String getTargetName() {
        return targetName;
    }

    public void setTargetName(String targetName) {
        this.targetName = targetName;
    }

    public String getApplicationInstanceId() {
        return applicationInstanceId;
    }

    public void setApplicationInstanceId(String applicationInstanceId) {
        this.applicationInstanceId = applicationInstanceId;
    }

    public String getAuthnSourceInstanceId() {
        return authnSourceInstanceId;
    }

    public void setAuthnSourceInstanceId(String authnSourceInstanceId) {
        this.authnSourceInstanceId = authnSourceInstanceId;
    }

    public String getLoginStateId() {
        return loginStateId;
    }

    public void setLoginStateId(String loginStateId) {
        this.loginStateId = loginStateId;
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    public String getIp() {
        return ip;
    }

    public void setIp(String ip) {
        this.ip = ip;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public void setUserAgent(String userAgent) {
        this.userAgent = userAgent;
    }

    public String getRequestPath() {
        return requestPath;
    }

    public void setRequestPath(String requestPath) {
        this.requestPath = requestPath;
    }

    public String getResultCode() {
        return resultCode;
    }

    public void setResultCode(String resultCode) {
        this.resultCode = resultCode;
    }

    public String getDetailJson() {
        return detailJson;
    }

    public void setDetailJson(String detailJson) {
        this.detailJson = detailJson;
    }
}
