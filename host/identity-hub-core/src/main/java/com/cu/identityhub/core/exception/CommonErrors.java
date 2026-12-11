package com.cu.identityhub.core.exception;

import com.cu.identityhub.core.exception.ErrorDefinition;

/**
 * 普通 API 与服务基础设施的稳定错误定义。
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class CommonErrors {

    /** 请求参数或格式非法。 */
    public static final ErrorDefinition BAD_REQUEST =
            new ErrorDefinition("BAD_REQUEST", "Invalid request");
    /** 请求的资源不存在。 */
    public static final ErrorDefinition NOT_FOUND =
            new ErrorDefinition("NOT_FOUND", "Resource not found");

    /** Missing required parameters. */
    public static final ErrorDefinition MISSING_PARAMS =
            new ErrorDefinition("MISSING_PARAMS", "Missing required parameters");

    /** Invalid CSRF token. */
    public static final ErrorDefinition INVALID_CSRF_TOKEN =
            new ErrorDefinition("INVALID_CSRF_TOKEN", "Invalid CSRF token");

    /** Admin session required. */
    public static final ErrorDefinition ADMIN_SESSION_REQUIRED =
            new ErrorDefinition("ADMIN_SESSION_REQUIRED", "Admin session required");

    /** Portal session required. */
    public static final ErrorDefinition PORTAL_SESSION_REQUIRED =
            new ErrorDefinition("PORTAL_SESSION_REQUIRED", "Portal session required");

    /** Internal application OIDC login failed. */
    public static final ErrorDefinition OIDC_LOGIN_FAILED =
            new ErrorDefinition("OIDC_LOGIN_FAILED", "OIDC login failed");

    /** Internal server error. */
    public static final ErrorDefinition INTERNAL_ERROR =
            new ErrorDefinition("INTERNAL_ERROR", "Internal server error");

    private CommonErrors() {
    }
}
