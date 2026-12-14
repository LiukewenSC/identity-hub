package com.cu.identityhub.host.audit;

/**
 * 审计结果：成功、失败与准入拒绝。DENIED 专指策略拒绝，FAILURE 指执行失败。
 *
 * @author kewen
 * @since 2026-12-14
 */
public enum AuditOutcome {

    /** 操作成功。 */
    SUCCESS,

    /** 操作失败或认证失败。 */
    FAILURE,

    /** 策略或准入拒绝。 */
    DENIED
}
