package com.cu.identityhub.admin.audit.dto;

import com.cu.identityhub.host.audit.AuditEventView;
import com.cu.identityhub.host.audit.AuditPage;

import java.util.List;

/**
 * 审计分页响应。
 *
 * @param items 当前页列表项
 * @param total 匹配总数
 * @param page  页码
 * @param size  每页条数
 * @author kewen
 * @since 2026-12-14
 */
public record AuditEventPageResp(List<AuditEventSummaryResp> items, long total, int page, int size) {

    /**
     * 从分页读模型映射响应。
     *
     * @param page 审计分页
     * @return 分页响应
     */
    public static AuditEventPageResp from(AuditPage page) {
        List<AuditEventSummaryResp> items = page.items().stream()
                .map(AuditEventSummaryResp::from)
                .toList();
        return new AuditEventPageResp(items, page.total(), page.page(), page.size());
    }
}
