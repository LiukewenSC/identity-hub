package com.example.logindemo.exception;

public enum ErrorCode {
    INVALID_LOGIN_STATE("INVALID_LOGIN_STATE", "Invalid login state or login state expired"),
    LOGIN_STATE_ALREADY_FINISHED("LOGIN_STATE_ALREADY_FINISHED", "Login state already finished"),
    INVALID_LOGIN_STATE_FORMAT("INVALID_LOGIN_STATE_FORMAT", "Invalid login state ID format"),
    SESSION_BINDING_MISMATCH("SESSION_BINDING_MISMATCH", "Session binding mismatch"),
    SESSION_NOT_FOUND("SESSION_NOT_FOUND", "Bound session not found or expired"),
    INVALID_SP_CODE("INVALID_SP_CODE", "Invalid or corrupted SP code"),
    STAGE_NOT_ALLOWED("STAGE_NOT_ALLOWED", "Current stage does not allow this operation"),
    APP_NOT_FOUND("APP_NOT_FOUND", "Application not found"),
    AUTH_SOURCE_NOT_FOUND("AUTH_SOURCE_NOT_FOUND", "Authentication source not found"),
    AUTH_SOURCE_DISABLED("AUTH_SOURCE_DISABLED", "Authentication source is disabled"),
    AUTH_SOURCE_NOT_IN_WHITELIST("AUTH_SOURCE_NOT_IN_WHITELIST", "Auth source not in allowed whitelist"),
    PLUGIN_NOT_FOUND("PLUGIN_NOT_FOUND", "Authentication plugin not found"),
    PLUGIN_TYPE_MISMATCH("PLUGIN_TYPE_MISMATCH", "Plugin does not support inline authentication"),
    LOGIN_TRACE_ID_EXPIRED("LOGIN_TRACE_ID_EXPIRED", "Trace ID expired or not found"),
    TRACE_NOT_MATCH_LOGIN_STATE("TRACE_NOT_MATCH_LOGIN_STATE", "Trace does not belong to this login state"),
    TRACE_ALREADY_CONSUMED("TRACE_ALREADY_CONSUMED", "Trace has already been consumed"),
    AUTHENTICATION_FAILED("AUTHENTICATION_FAILED", "Authentication failed"),
    USER_NOT_FOUND("USER_NOT_FOUND", "User not found"),
    USER_IS_LOCKED("USER_IS_LOCKED", "User is locked"),
    USER_IS_NOT_ENABLED("USER_IS_NOT_ENABLED", "User is not enabled"),
    USER_IS_ARCHIVED("USER_IS_ARCHIVED", "User is archived"),
    USER_ERROR_PASSWORD("USER_ERROR_PASSWORD", "Incorrect password"),
    APPLICATION_PERMISSION_DENIED("APPLICATION_PERMISSION_DENIED", "Application permission denied"),
    INVALID_CSRF_TOKEN("INVALID_CSRF_TOKEN", "Invalid CSRF token"),
    INVALID_CLIENT("invalid_client", "Invalid client credentials"),
    INVALID_GRANT("invalid_grant", "Invalid or expired authorization code"),
    INVALID_TOKEN("invalid_token", "Invalid access token"),
    UNSUPPORTED_GRANT_TYPE("unsupported_grant_type", "Unsupported grant type"),
    MISSING_PARAMS("MISSING_PARAMS", "Missing required parameters"),
    INTERNAL_ERROR("INTERNAL_ERROR", "Internal server error");

    private final String code;
    private final String message;

    ErrorCode(String code, String message) {
        this.code = code;
        this.message = message;
    }

    public String getCode() { return code; }
    public String getMessage() { return message; }
}
