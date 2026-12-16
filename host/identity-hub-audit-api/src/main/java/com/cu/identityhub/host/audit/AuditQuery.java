package com.cu.identityhub.host.audit;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 审计查询条件：以结构化过滤为主，可选详情关键词按存储分词近似匹配（不承诺两模式逐条一致），
 * 除详情关键词外不依赖任一存储的全文检索或 SQL 语义。
 *
 * <p>分页使用 1 起始页码；最大页大小与深分页上限由查询服务统一校验。</p>
 *
 * @param occurredFrom           发生时间下界（含），可为空
 * @param occurredTo             发生时间上界（不含），可为空
 * @param categories             类别过滤，空表示不过滤
 * @param actions                动作过滤，空表示不过滤
 * @param outcomes               结果过滤，空表示不过滤
 * @param actorType              操作者类型过滤，可为空
 * @param actorId                操作者标识过滤，可为空
 * @param targetType             目标类型过滤，可为空
 * @param targetId               目标标识过滤，可为空
 * @param applicationInstanceId  应用实例业务标识过滤，可为空
 * @param authnSourceInstanceId  认证源实例业务标识过滤，可为空
 * @param loginStateId           登录态标识原文过滤，可为空；查询服务摘要后按存储摘要匹配
 * @param traceId                认证追踪标识原文过滤，可为空；查询服务摘要后按存储摘要匹配
 * @param ip                     客户端 IP 过滤，可为空
 * @param resultCode             结果码过滤，可为空
 * @param detailKeyword          详情关键词过滤，只作用于净化后的详情内容，可为空
 * @param page                   页码，从 1 开始
 * @param size                   每页条数
 * @author kewen
 * @since 2026-12-14
 */
public record AuditQuery(
        Instant occurredFrom,
        Instant occurredTo,
        Set<AuditCategory> categories,
        Set<String> actions,
        Set<AuditOutcome> outcomes,
        AuditActorType actorType,
        String actorId,
        String targetType,
        String targetId,
        String applicationInstanceId,
        String authnSourceInstanceId,
        String loginStateId,
        String traceId,
        String ip,
        String resultCode,
        String detailKeyword,
        int page,
        int size) {

    /**
     * 规范化集合字段与详情关键词；分页原样保留，非法值由查询服务显式拒绝，
     * 不在此静默纠正，否则深分页/非法页码契约在服务层失效。
     * 详情关键词只做空白规范化（去首尾空白、空白归一为空表示不过滤），
     * 长度合法性由查询服务判定，保证两存储模式行为一致。
     */
    public AuditQuery {
        categories = copy(categories);
        actions = copy(actions);
        outcomes = copy(outcomes);
        detailKeyword = detailKeyword == null || detailKeyword.isBlank() ? null : detailKeyword.trim();
    }

    /**
     * 返回查询偏移量。
     *
     * @return 从 0 开始的偏移量
     */
    public long offset() {
        return (long) (page - 1) * size;
    }

    /**
     * 创建查询构造器。
     *
     * @return 查询构造器
     */
    public static Builder builder() {
        return new Builder();
    }

    private static <T> Set<T> copy(Set<T> values) {
        if (values == null) {
            return Set.of();
        }
        // 过滤 null 元素：仓储层对含 null 的集合会生成空 IN 子句导致查询失败。
        Set<T> copied = new LinkedHashSet<>();
        for (T value : values) {
            if (value != null) {
                copied.add(value);
            }
        }
        return Collections.unmodifiableSet(copied);
    }

    /**
     * 查询构造器：为管理端请求提供可读的链式构造。
     *
     * @author kewen
     * @since 2026-12-14
     */
    public static final class Builder {

        /** 发生时间下界。 */
        private Instant occurredFrom;

        /** 发生时间上界。 */
        private Instant occurredTo;

        /** 类别过滤。 */
        private Set<AuditCategory> categories = Set.of();

        /** 动作过滤。 */
        private Set<String> actions = Set.of();

        /** 结果过滤。 */
        private Set<AuditOutcome> outcomes = Set.of();

        /** 操作者类型。 */
        private AuditActorType actorType;

        /** 操作者标识。 */
        private String actorId;

        /** 目标类型。 */
        private String targetType;

        /** 目标标识。 */
        private String targetId;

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

        /** 结果码。 */
        private String resultCode;

        /** 详情关键词。 */
        private String detailKeyword;

        /** 页码。 */
        private int page = 1;

        /** 每页条数。 */
        private int size = 20;

        private Builder() {
        }

        /**
         * 设置发生时间范围。
         *
         * @param from 下界（含），可为空
         * @param to   上界（不含），可为空
         * @return 当前构造器
         */
        public Builder occurredBetween(Instant from, Instant to) {
            this.occurredFrom = from;
            this.occurredTo = to;
            return this;
        }

        /**
         * 设置类别过滤。
         *
         * @param value 类别集合
         * @return 当前构造器
         */
        public Builder categories(Set<AuditCategory> value) {
            this.categories = value == null ? Set.of() : value;
            return this;
        }

        /**
         * 设置动作过滤。
         *
         * @param value 动作集合
         * @return 当前构造器
         */
        public Builder actions(Set<String> value) {
            this.actions = value == null ? Set.of() : value;
            return this;
        }

        /**
         * 设置结果过滤。
         *
         * @param value 结果集合
         * @return 当前构造器
         */
        public Builder outcomes(Set<AuditOutcome> value) {
            this.outcomes = value == null ? Set.of() : value;
            return this;
        }

        /**
         * 设置操作者类型。
         *
         * @param value 操作者类型
         * @return 当前构造器
         */
        public Builder actorType(AuditActorType value) {
            this.actorType = value;
            return this;
        }

        /**
         * 设置操作者标识。
         *
         * @param value 操作者标识
         * @return 当前构造器
         */
        public Builder actorId(String value) {
            this.actorId = value;
            return this;
        }

        /**
         * 设置目标过滤。
         *
         * @param type 目标类型
         * @param id   目标标识
         * @return 当前构造器
         */
        public Builder target(String type, String id) {
            this.targetType = type;
            this.targetId = id;
            return this;
        }

        /**
         * 设置应用实例过滤。
         *
         * @param value 应用实例业务标识
         * @return 当前构造器
         */
        public Builder applicationInstanceId(String value) {
            this.applicationInstanceId = value;
            return this;
        }

        /**
         * 设置认证源实例过滤。
         *
         * @param value 认证源实例业务标识
         * @return 当前构造器
         */
        public Builder authnSourceInstanceId(String value) {
            this.authnSourceInstanceId = value;
            return this;
        }

        /**
         * 设置登录态过滤。
         *
         * @param value 登录态标识
         * @return 当前构造器
         */
        public Builder loginStateId(String value) {
            this.loginStateId = value;
            return this;
        }

        /**
         * 设置追踪标识过滤。
         *
         * @param value 认证追踪标识
         * @return 当前构造器
         */
        public Builder traceId(String value) {
            this.traceId = value;
            return this;
        }

        /**
         * 设置客户端 IP 过滤。
         *
         * @param value 客户端 IP
         * @return 当前构造器
         */
        public Builder ip(String value) {
            this.ip = value;
            return this;
        }

        /**
         * 设置结果码过滤。
         *
         * @param value 结果码
         * @return 当前构造器
         */
        public Builder resultCode(String value) {
            this.resultCode = value;
            return this;
        }

        /**
         * 设置详情关键词过滤，只作用于净化后的详情内容。
         *
         * @param value 详情关键词，可为空表示不过滤
         * @return 当前构造器
         */
        public Builder detailKeyword(String value) {
            this.detailKeyword = value;
            return this;
        }

        /**
         * 设置分页。
         *
         * @param pageValue 页码
         * @param sizeValue 每页条数
         * @return 当前构造器
         */
        public Builder page(int pageValue, int sizeValue) {
            this.page = pageValue;
            this.size = sizeValue;
            return this;
        }

        /**
         * 构造查询。
         *
         * @return 审计查询
         */
        public AuditQuery build() {
            return new AuditQuery(occurredFrom, occurredTo, categories, actions, outcomes,
                    actorType, actorId, targetType, targetId, applicationInstanceId,
                    authnSourceInstanceId, loginStateId, traceId, ip, resultCode, detailKeyword,
                    page, size);
        }
    }
}
