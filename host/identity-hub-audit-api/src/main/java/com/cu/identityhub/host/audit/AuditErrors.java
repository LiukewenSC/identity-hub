package com.cu.identityhub.host.audit;

import com.cu.identityhub.core.exception.ErrorDefinition;

/**
 * 审计查询与存储的稳定错误定义。
 *
 * @author kewen
 * @since 2026-12-14
 */
public final class AuditErrors {

    /** 审计事件不存在。 */
    public static final ErrorDefinition AUDIT_EVENT_NOT_FOUND =
            new ErrorDefinition("AUDIT_EVENT_NOT_FOUND", "Audit event not found");

    /** 请求页码超出深分页上限。 */
    public static final ErrorDefinition DEEP_PAGINATION_NOT_SUPPORTED =
            new ErrorDefinition("DEEP_PAGINATION_NOT_SUPPORTED", "Deep pagination is not supported");

    /** 页码小于 1。 */
    public static final ErrorDefinition INVALID_PAGE =
            new ErrorDefinition("INVALID_PAGE", "Page is out of range");

    /** 每页条数超出允许范围。 */
    public static final ErrorDefinition INVALID_PAGE_SIZE =
            new ErrorDefinition("INVALID_PAGE_SIZE", "Page size is out of range");

    /** 详情关键词长度超出允许范围（至少 2 个字符且不超过上限）。 */
    public static final ErrorDefinition INVALID_DETAIL_KEYWORD =
            new ErrorDefinition("INVALID_DETAIL_KEYWORD", "Detail keyword is out of range");

    /** 审计存储查询失败。 */
    public static final ErrorDefinition QUERY_FAILED =
            new ErrorDefinition("AUDIT_QUERY_FAILED", "Audit query failed");

    private AuditErrors() {
    }
}
