package com.cu.identityhub.host.authentication.error;

import com.cu.identityhub.core.exception.ErrorDefinition;

/**
 * 认证源实例与认证插件选择的稳定错误定义。
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class AuthenticationSourceErrors {

    /** Authentication plugin instance not found. */
    public static final ErrorDefinition AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND =
            new ErrorDefinition("AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND", "Authentication plugin instance not found");

    /** Authentication plugin instance is disabled. */
    public static final ErrorDefinition AUTHENTICATION_PLUGIN_INSTANCE_DISABLED =
            new ErrorDefinition("AUTHENTICATION_PLUGIN_INSTANCE_DISABLED", "Authentication plugin instance is disabled");

    /** Authentication plugin instance not in allowed whitelist. */
    public static final ErrorDefinition AUTHENTICATION_PLUGIN_INSTANCE_NOT_IN_WHITELIST =
            new ErrorDefinition("AUTHENTICATION_PLUGIN_INSTANCE_NOT_IN_WHITELIST", "Authentication plugin instance not in allowed whitelist");

    /** Authentication plugin not found. */
    public static final ErrorDefinition PLUGIN_NOT_FOUND =
            new ErrorDefinition("PLUGIN_NOT_FOUND", "Authentication plugin not found");

    /** Plugin does not support inline authentication. */
    public static final ErrorDefinition PLUGIN_TYPE_MISMATCH =
            new ErrorDefinition("PLUGIN_TYPE_MISMATCH", "Plugin does not support inline authentication");

    /** Authentication source already exists. */
    public static final ErrorDefinition AUTHENTICATION_SOURCE_ALREADY_EXISTS =
            new ErrorDefinition("AUTHENTICATION_SOURCE_ALREADY_EXISTS", "Authentication source already exists");

    /** Invalid authentication source ID. */
    public static final ErrorDefinition INVALID_AUTHENTICATION_SOURCE_ID =
            new ErrorDefinition("INVALID_AUTHENTICATION_SOURCE_ID", "Invalid authentication source ID");

    /** Authentication source icon file is invalid. */
    public static final ErrorDefinition ICON_FILE_INVALID =
            new ErrorDefinition("ICON_FILE_INVALID", "Authentication source icon file is invalid");

    private AuthenticationSourceErrors() {
    }
}
