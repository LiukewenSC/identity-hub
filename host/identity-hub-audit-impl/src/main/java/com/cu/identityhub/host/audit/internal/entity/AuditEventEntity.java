package com.cu.identityhub.host.audit.internal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * audit_event 表的 MyBatis-Plus 实体，只在审计持久化层使用。
 *
 * @author kewen
 * @since 2026-12-14
 */
@TableName("audit_event")
public class AuditEventEntity {

    /** 事件 ID，发布前雪花生成，作为主键与消费幂等键。 */
    @TableId(value = "id", type = IdType.INPUT)
    private Long id;

    /** 事件发生时间，epoch 毫秒。 */
    private long occurredAt;

    /** 事件类别。 */
    private String category;

    /** 动作名。 */
    private String action;

    /** 事件结果。 */
    private String outcome;

    /** 操作者类型。 */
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

    /** 净化后的详情 JSON。 */
    private String detailJson;

    /** 创建时间，epoch 毫秒。 */
    private long createTime;

    /** 更新时间，epoch 毫秒；审计行不可变，恒等于创建时间。 */
    private long updateTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    public long getCreateTime() {
        return createTime;
    }

    public void setCreateTime(long createTime) {
        this.createTime = createTime;
    }

    public long getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(long updateTime) {
        this.updateTime = updateTime;
    }
}
