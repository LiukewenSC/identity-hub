package com.cu.identityhub.host.audit;

import java.util.Optional;

/**
 * 审计查询服务：只读访问审计存储，不改变登录态、会话或任何业务状态。
 *
 * @author kewen
 * @since 2026-12-14
 */
public interface AuditQueryService {

    /**
     * 按结构化条件分页查询审计事件。
     *
     * @param query 查询条件
     * @return 分页结果
     * @throws com.cu.identityhub.core.exception.BusinessException 页码或页大小非法时抛出
     */
    AuditPage findPage(AuditQuery query);

    /**
     * 按事件 ID 查询单条审计事件。
     *
     * @param eventId 事件 ID
     * @return 事件视图；不存在时为空
     */
    Optional<AuditEventView> findById(long eventId);
}
