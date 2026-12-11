package com.cu.identityhub.host.notification.error;

import com.cu.identityhub.core.exception.ErrorDefinition;

/**
 * 通知源实例与默认通知设置的稳定错误定义。
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class NotificationSourceErrors {

    /** Notification plugin not found. */
    public static final ErrorDefinition NOTIFICATION_PLUGIN_NOT_FOUND =
            new ErrorDefinition("NOTIFICATION_PLUGIN_NOT_FOUND", "Notification plugin not found");

    /** Notification source not found. */
    public static final ErrorDefinition NOTIFICATION_SOURCE_NOT_FOUND =
            new ErrorDefinition("NOTIFICATION_SOURCE_NOT_FOUND", "Notification source not found");

    /** Notification source already exists. */
    public static final ErrorDefinition NOTIFICATION_SOURCE_ALREADY_EXISTS =
            new ErrorDefinition("NOTIFICATION_SOURCE_ALREADY_EXISTS", "Notification source already exists");

    /** Invalid notification source ID. */
    public static final ErrorDefinition INVALID_NOTIFICATION_SOURCE_ID =
            new ErrorDefinition("INVALID_NOTIFICATION_SOURCE_ID", "Invalid notification source ID");

    /** Another notification source of this plugin is already enabled. */
    public static final ErrorDefinition NOTIFICATION_SOURCE_ALREADY_ENABLED =
            new ErrorDefinition("NOTIFICATION_SOURCE_ALREADY_ENABLED", "Another notification source of this plugin is already enabled");

    /** Notification source is not enabled. */
    public static final ErrorDefinition NOTIFICATION_SOURCE_NOT_ENABLED =
            new ErrorDefinition("NOTIFICATION_SOURCE_NOT_ENABLED", "Notification source is not enabled");

    /** Default notification source is not configured. */
    public static final ErrorDefinition NOTIFICATION_DEFAULT_NOT_CONFIGURED =
            new ErrorDefinition("NOTIFICATION_DEFAULT_NOT_CONFIGURED", "Default notification source is not configured");

    /** Notification plugin does not support the requested category. */
    public static final ErrorDefinition NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED =
            new ErrorDefinition("NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED", "Notification plugin does not support the requested category");

    /** System notification recipient is not configured. */
    public static final ErrorDefinition NOTIFICATION_SYSTEM_RECIPIENT_NOT_CONFIGURED =
            new ErrorDefinition("NOTIFICATION_SYSTEM_RECIPIENT_NOT_CONFIGURED", "System notification recipient is not configured");

    private NotificationSourceErrors() {
    }
}
