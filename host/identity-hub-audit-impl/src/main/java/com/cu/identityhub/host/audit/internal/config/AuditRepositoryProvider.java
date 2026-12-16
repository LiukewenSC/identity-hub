package com.cu.identityhub.host.audit.internal.config;

/**
 * 审计仓储实现类型：同一时刻只允许启用一个。
 *
 * @author kewen
 * @since 2026-12-14
 */
public enum AuditRepositoryProvider {

    /** MySQL 8，v1 实现。 */
    MYSQL,

    /** Elasticsearch 8，替代存储实现。 */
    ELASTICSEARCH,

    /** 阿里云 SLS，后续变更评估。 */
    SLS
}
