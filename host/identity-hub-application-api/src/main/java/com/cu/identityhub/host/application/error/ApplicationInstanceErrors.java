package com.cu.identityhub.host.application.error;

import com.cu.identityhub.core.exception.ErrorDefinition;

/**
 * 应用插件实例与授权准入的稳定错误定义。
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class ApplicationInstanceErrors {

    /** Application not found. */
    public static final ErrorDefinition APP_NOT_FOUND =
            new ErrorDefinition("APP_NOT_FOUND", "Application not found");

    /** Application plugin not found. */
    public static final ErrorDefinition APPLICATION_PLUGIN_NOT_FOUND =
            new ErrorDefinition("APPLICATION_PLUGIN_NOT_FOUND", "Application plugin not found");

    /** Application permission denied. */
    public static final ErrorDefinition APPLICATION_PERMISSION_DENIED =
            new ErrorDefinition("APPLICATION_PERMISSION_DENIED", "Application permission denied");

    /** Application plugin instance not found. */
    public static final ErrorDefinition APPLICATION_PLUGIN_INSTANCE_NOT_FOUND =
            new ErrorDefinition("APPLICATION_PLUGIN_INSTANCE_NOT_FOUND", "Application plugin instance not found");

    /** Application plugin instance already exists. */
    public static final ErrorDefinition APPLICATION_PLUGIN_INSTANCE_ALREADY_EXISTS =
            new ErrorDefinition("APPLICATION_PLUGIN_INSTANCE_ALREADY_EXISTS", "Application plugin instance already exists");

    /** Invalid application plugin instance ID. */
    public static final ErrorDefinition INVALID_APPLICATION_PLUGIN_INSTANCE_ID =
            new ErrorDefinition("INVALID_APPLICATION_PLUGIN_INSTANCE_ID", "Invalid application plugin instance ID");

    /** Invalid application plugin instance configuration. */
    public static final ErrorDefinition INVALID_APPLICATION_PLUGIN_INSTANCE_CONFIG =
            new ErrorDefinition("INVALID_APPLICATION_PLUGIN_INSTANCE_CONFIG", "Invalid application plugin instance configuration");

    /** Application plugin instance is disabled. */
    public static final ErrorDefinition APPLICATION_PLUGIN_INSTANCE_DISABLED =
            new ErrorDefinition("APPLICATION_PLUGIN_INSTANCE_DISABLED", "Application plugin instance is disabled");

    /** System application instance is protected from edit, binding change, disable and delete. */
    public static final ErrorDefinition SYSTEM_APPLICATION_PROTECTED =
            new ErrorDefinition("SYSTEM_APPLICATION_PROTECTED", "System application instance is protected");

    /** Application access denied by access grants. */
    public static final ErrorDefinition APP_ACCESS_DENIED =
            new ErrorDefinition("APP_ACCESS_DENIED", "Application access denied");

    /** Application access grant already exists. */
    public static final ErrorDefinition APPLICATION_ACCESS_GRANT_ALREADY_EXISTS =
            new ErrorDefinition("APPLICATION_ACCESS_GRANT_ALREADY_EXISTS", "Application access grant already exists");

    /** Application access subject is unavailable (not found, archived, disabled, or not in bound system). */
    public static final ErrorDefinition APPLICATION_ACCESS_SUBJECT_UNAVAILABLE =
            new ErrorDefinition("APPLICATION_ACCESS_SUBJECT_UNAVAILABLE", "Application access subject is unavailable");

    /** Application still has role-based access grants that block permission-system binding changes. */
    public static final ErrorDefinition APPLICATION_ACCESS_BINDING_BLOCKED =
            new ErrorDefinition("APPLICATION_ACCESS_BINDING_BLOCKED", "Application access grants block binding change");

    /** Application icon file is invalid (missing, deleted, or wrong business type). */
    public static final ErrorDefinition ICON_FILE_INVALID =
            new ErrorDefinition("ICON_FILE_INVALID", "Application icon file is invalid");

    /** The last role access grant of the admin application cannot be removed. */
    public static final ErrorDefinition APPLICATION_ACCESS_LAST_ROLE_PROTECTED =
            new ErrorDefinition("APPLICATION_ACCESS_LAST_ROLE_PROTECTED", "Last admin access role is protected");

    private ApplicationInstanceErrors() {
    }
}
