package com.cu.identityhub.kernel.authentication.error;

import com.cu.identityhub.core.exception.ErrorDefinition;

/**
 * 认证轨迹的稳定错误定义：轨迹缺失、归属不匹配或已消费。
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class AuthTraceErrors {

    /** Trace ID expired or not found. */
    public static final ErrorDefinition LOGIN_TRACE_ID_EXPIRED =
            new ErrorDefinition("LOGIN_TRACE_ID_EXPIRED", "Trace ID expired or not found");

    /** Trace does not belong to this login state. */
    public static final ErrorDefinition TRACE_NOT_MATCH_LOGIN_STATE =
            new ErrorDefinition("TRACE_NOT_MATCH_LOGIN_STATE", "Trace does not belong to this login state");

    /** Trace has already been consumed. */
    public static final ErrorDefinition TRACE_ALREADY_CONSUMED =
            new ErrorDefinition("TRACE_ALREADY_CONSUMED", "Trace has already been consumed");

    private AuthTraceErrors() {
    }
}
