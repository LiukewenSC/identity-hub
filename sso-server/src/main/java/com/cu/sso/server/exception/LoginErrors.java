package com.cu.sso.server.exception;

import com.cu.sso.core.exception.ErrorDefinition;

/**
 * 登录流程、登录态与认证轨迹的稳定错误定义。
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class LoginErrors {

    /** Invalid login state or login state expired. */
    public static final ErrorDefinition INVALID_LOGIN_STATE =
            new ErrorDefinition("INVALID_LOGIN_STATE", "Invalid login state or login state expired");

    /** Login state already finished. */
    public static final ErrorDefinition LOGIN_STATE_ALREADY_FINISHED =
            new ErrorDefinition("LOGIN_STATE_ALREADY_FINISHED", "Login state already finished");

    /** Invalid login state ID format. */
    public static final ErrorDefinition INVALID_LOGIN_STATE_FORMAT =
            new ErrorDefinition("INVALID_LOGIN_STATE_FORMAT", "Invalid login state ID format");

    /** Session binding mismatch. */
    public static final ErrorDefinition SESSION_BINDING_MISMATCH =
            new ErrorDefinition("SESSION_BINDING_MISMATCH", "Session binding mismatch");

    /** Bound session not found or expired. */
    public static final ErrorDefinition SESSION_NOT_FOUND =
            new ErrorDefinition("SESSION_NOT_FOUND", "Bound session not found or expired");

    /** Invalid or corrupted SP code. */
    public static final ErrorDefinition INVALID_SP_CODE =
            new ErrorDefinition("INVALID_SP_CODE", "Invalid or corrupted SP code");

    /** Current stage does not allow this operation. */
    public static final ErrorDefinition STAGE_NOT_ALLOWED =
            new ErrorDefinition("STAGE_NOT_ALLOWED", "Current stage does not allow this operation");

    /** Trace ID expired or not found. */
    public static final ErrorDefinition LOGIN_TRACE_ID_EXPIRED =
            new ErrorDefinition("LOGIN_TRACE_ID_EXPIRED", "Trace ID expired or not found");

    /** Trace does not belong to this login state. */
    public static final ErrorDefinition TRACE_NOT_MATCH_LOGIN_STATE =
            new ErrorDefinition("TRACE_NOT_MATCH_LOGIN_STATE", "Trace does not belong to this login state");

    /** Trace has already been consumed. */
    public static final ErrorDefinition TRACE_ALREADY_CONSUMED =
            new ErrorDefinition("TRACE_ALREADY_CONSUMED", "Trace has already been consumed");

    private LoginErrors() {
    }
}
