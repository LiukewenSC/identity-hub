package com.cu.sso.server.application.error;

import com.cu.sso.core.exception.ErrorDefinition;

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

    private ApplicationInstanceErrors() {
    }
}
