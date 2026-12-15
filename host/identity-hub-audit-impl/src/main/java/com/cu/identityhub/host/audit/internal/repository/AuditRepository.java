package com.cu.identityhub.host.audit.internal.repository;

import com.cu.identityhub.host.audit.AuditEventView;
import com.cu.identityhub.host.audit.AuditPage;
import com.cu.identityhub.host.audit.AuditQuery;
import com.cu.identityhub.host.audit.internal.model.AuditEventPayload;

import java.time.Instant;
import java.util.Optional;

/**
 * 审计仓储端口：同一时刻只有一个实现，查询与写入均使用中立模型。
 *
 * @author kewen
 * @since 2026-12-14
 */
public interface AuditRepository {

    /**
     * 幂等写入一条审计事件；事件 ID 已存在时视为成功。
     *
     * @param event 审计事件载荷
     */
    void save(AuditEventPayload event);

    /**
     * 按结构化条件分页查询。
     *
     * @param query 查询条件
     * @return 分页结果
     */
    AuditPage findPage(AuditQuery query);

    /**
     * 按事件 ID 查询单条事件。
     *
     * @param eventId 事件 ID
     * @return 事件视图；不存在时为空
     */
    Optional<AuditEventView> findById(long eventId);

    /**
     * 删除早于截止时间的事件。
     *
     * @param cutoff            截止时间（不含）
     * @param batchSize         单批删除行数
     * @param maxBatchesPerRun  单次清理最多执行的批数
     * @return 删除数量
     */
    long purgeBefore(Instant cutoff, int batchSize, int maxBatchesPerRun);
}
