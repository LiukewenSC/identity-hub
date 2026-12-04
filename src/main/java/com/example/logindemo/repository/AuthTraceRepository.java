package com.example.logindemo.repository;

import com.example.logindemo.model.AuthTrace;

import java.util.Optional;

/**
 * 认证轨迹仓储：auth_trace 表的读写；结果更新与消费均使用条件 UPDATE，
 * 保证同一 trace 只能成功认证一次、只能被消费一次。
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface AuthTraceRepository {

    /** 插入新的认证轨迹（状态 PENDING）。 */
    void save(AuthTrace trace);

    /** 按 traceId 查询未过期轨迹；不存在或已过期返回空 Optional。 */
    Optional<AuthTrace> findById(String traceId);

    /** 条件更新认证结果（仅 PENDING 且未过期）；成功后状态为 AUTHENTICATED，失败回到 PENDING；返回受影响行数。 */
    int updateAuthResult(String traceId, String username, String userUuid,
                         String displayName, boolean authSuccess);

    /**
     * Atomically consume an authenticated trace. Returns affected row count.
     * Only succeeds if status=AUTHENTICATED and not expired.
     */
    int consumeTrace(String traceId);

    /** 物理删除轨迹。 */
    void deleteById(String traceId);
}
