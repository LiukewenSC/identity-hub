package com.cu.sso.server.exception;

import com.cu.sso.core.exception.ErrorDefinition;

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

    /** Admin API is disabled. */
    public static final ErrorDefinition ADMIN_API_DISABLED =
            new ErrorDefinition("ADMIN_API_DISABLED", "Admin API is disabled");

    /** Invalid admin token. */
    public static final ErrorDefinition INVALID_ADMIN_TOKEN =
            new ErrorDefinition("INVALID_ADMIN_TOKEN", "Invalid admin token");

    /** Internal server error. */
    public static final ErrorDefinition INTERNAL_ERROR =
            new ErrorDefinition("INTERNAL_ERROR", "Internal server error");

    private CommonErrors() {
    }
}
