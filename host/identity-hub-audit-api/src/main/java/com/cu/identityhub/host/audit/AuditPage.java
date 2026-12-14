package com.cu.identityhub.host.audit;

import java.util.List;

/**
 * 审计分页结果：包含当前页事件、匹配总数与分页参数。
 *
 * @param items 当前页事件
 * @param total 匹配总数
 * @param page  页码
 * @param size  每页条数
 * @author kewen
 * @since 2026-12-14
 */
public record AuditPage(List<AuditEventView> items, long total, int page, int size) {

    /**
     * 复制列表，避免调用方修改内部集合。
     */
    public AuditPage {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
