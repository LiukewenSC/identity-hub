package com.cu.identityhub.host.audit;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 审计事件命令：调用方只表达语义字段，事件时间、事件 ID、净化和持久化由审计实现负责。
 *
 * <p>命令是不可变快照；详情中的 null 键和 null 值会被丢弃。命令构造失败由
 * {@link AuditRecorder} 捕获并按无效事件处理，不会改变业务结果。</p>
 *
 * @param category               事件类别
 * @param action                 稳定动作名，例如 {@code authn.login.completed}
 * @param outcome                事件结果
 * @param actorType              操作者类型
 * @param actorId                操作者标识，可为空
 * @param actorName              操作者展示名快照，可为空
 * @param targetType             目标类型，可为空
 * @param targetId               目标标识，可为空
 * @param targetName             目标展示名快照，可为空
 * @param applicationInstanceId  应用实例业务标识，可为空
 * @param authnSourceInstanceId  认证源实例业务标识，可为空
 * @param loginStateId           登录态标识，可为空
 * @param traceId                认证追踪标识，可为空
 * @param ip                     客户端 IP，可为空
 * @param userAgent              User-Agent，可为空；实现会截断
 * @param requestPath            请求路径，可为空；实现会去掉查询串
 * @param resultCode             稳定结果码，可为空
 * @param detail                 扩展详情；实现会净化并限制大小
 * @author kewen
 * @since 2026-12-14
 */
public record AuditEventCommand(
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
        Map<String, Object> detail) {

    /**
     * 校验必填字段并复制详情。
     *
     * @throws IllegalArgumentException 类别、动作或结果缺失时抛出
     */
    public AuditEventCommand {
        if (category == null) {
            throw new IllegalArgumentException("category is required");
        }
        if (action == null || action.isBlank()) {
            throw new IllegalArgumentException("action is required");
        }
        if (outcome == null) {
            throw new IllegalArgumentException("outcome is required");
        }
        action = action.trim();
        actorType = actorType == null ? AuditActorType.SYSTEM : actorType;
        Map<String, Object> copied = new LinkedHashMap<>();
        if (detail != null) {
            detail.forEach((key, value) -> {
                if (key != null && value != null) {
                    copied.put(key, value);
                }
            });
        }
        detail = Collections.unmodifiableMap(copied);
    }

    /**
     * 创建命令构造器。
     *
     * @return 命令构造器
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * 命令构造器：为多字段事件提供可读的链式构造，避免长参数列表。
     *
     * @author kewen
     * @since 2026-12-14
     */
    public static final class Builder {

        /** 事件类别。 */
        private AuditCategory category;

        /** 稳定动作名。 */
        private String action;

        /** 事件结果。 */
        private AuditOutcome outcome;

        /** 操作者类型。 */
        private AuditActorType actorType = AuditActorType.SYSTEM;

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

        /** 扩展详情。 */
        private Map<String, Object> detail = Map.of();

        private Builder() {
        }

        /**
         * 设置事件类别。
         *
         * @param value 事件类别
         * @return 当前构造器
         */
        public Builder category(AuditCategory value) {
            this.category = value;
            return this;
        }

        /**
         * 设置动作名。
         *
         * @param value 稳定动作名
         * @return 当前构造器
         */
        public Builder action(String value) {
            this.action = value;
            return this;
        }

        /**
         * 设置事件结果。
         *
         * @param value 事件结果
         * @return 当前构造器
         */
        public Builder outcome(AuditOutcome value) {
            this.outcome = value;
            return this;
        }

        /**
         * 设置操作者。
         *
         * @param type 操作者类型
         * @param id   操作者标识，可为空
         * @param name 操作者展示名，可为空
         * @return 当前构造器
         */
        public Builder actor(AuditActorType type, String id, String name) {
            this.actorType = type;
            this.actorId = id;
            this.actorName = name;
            return this;
        }

        /**
         * 设置目标。
         *
         * @param type 目标类型，可为空
         * @param id   目标标识，可为空
         * @param name 目标展示名，可为空
         * @return 当前构造器
         */
        public Builder target(String type, String id, String name) {
            this.targetType = type;
            this.targetId = id;
            this.targetName = name;
            return this;
        }

        /**
         * 设置应用实例业务标识。
         *
         * @param value 应用实例业务标识
         * @return 当前构造器
         */
        public Builder applicationInstanceId(String value) {
            this.applicationInstanceId = value;
            return this;
        }

        /**
         * 设置认证源实例业务标识。
         *
         * @param value 认证源实例业务标识
         * @return 当前构造器
         */
        public Builder authnSourceInstanceId(String value) {
            this.authnSourceInstanceId = value;
            return this;
        }

        /**
         * 设置登录态标识。
         *
         * @param value 登录态标识
         * @return 当前构造器
         */
        public Builder loginStateId(String value) {
            this.loginStateId = value;
            return this;
        }

        /**
         * 设置认证追踪标识。
         *
         * @param value 认证追踪标识
         * @return 当前构造器
         */
        public Builder traceId(String value) {
            this.traceId = value;
            return this;
        }

        /**
         * 设置客户端 IP。
         *
         * @param value 客户端 IP
         * @return 当前构造器
         */
        public Builder ip(String value) {
            this.ip = value;
            return this;
        }

        /**
         * 设置 User-Agent。
         *
         * @param value User-Agent
         * @return 当前构造器
         */
        public Builder userAgent(String value) {
            this.userAgent = value;
            return this;
        }

        /**
         * 设置请求路径。
         *
         * @param value 请求路径
         * @return 当前构造器
         */
        public Builder requestPath(String value) {
            this.requestPath = value;
            return this;
        }

        /**
         * 设置稳定结果码。
         *
         * @param value 稳定结果码
         * @return 当前构造器
         */
        public Builder resultCode(String value) {
            this.resultCode = value;
            return this;
        }

        /**
         * 设置扩展详情。
         *
         * @param value 扩展详情
         * @return 当前构造器
         */
        public Builder detail(Map<String, Object> value) {
            this.detail = value == null ? Map.of() : value;
            return this;
        }

        /**
         * 构造命令。
         *
         * @return 审计事件命令
         * @throws IllegalArgumentException 必填字段缺失时抛出
         */
        public AuditEventCommand build() {
            return new AuditEventCommand(category, action, outcome, actorType, actorId, actorName,
                    targetType, targetId, targetName, applicationInstanceId,
                    authnSourceInstanceId, loginStateId, traceId, ip, userAgent,
                    requestPath, resultCode, detail);
        }
    }
}
