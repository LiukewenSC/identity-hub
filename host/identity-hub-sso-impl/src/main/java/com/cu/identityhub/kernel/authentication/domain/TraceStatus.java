package com.cu.identityhub.kernel.authentication.domain;

/**
 * 认证轨迹（AuthTrace）状态：trace 是一次认证交互的一次性凭据。
 *
 * @author kewen
 * @since 2026-09-25
 */
public enum TraceStatus {
    /** 已创建、等待认证结果；认证失败时也会回到该状态。 */
    PENDING,
    /** 认证成功，可被登录流程一次性消费；消费走条件 UPDATE。 */
    AUTHENTICATED,
    /** 已被登录流程消费；同一 traceId 不能再次推进登录态。 */
    CONSUMED
}
