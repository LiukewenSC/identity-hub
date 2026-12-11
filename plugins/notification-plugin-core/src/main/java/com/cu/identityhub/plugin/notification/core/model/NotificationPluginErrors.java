package com.cu.identityhub.plugin.notification.core.model;

import com.cu.identityhub.core.exception.ErrorDefinition;

/**
 * 通知插件契约的稳定错误定义。
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class NotificationPluginErrors {

    /** 通知源实例配置非法。 */
    public static final ErrorDefinition INVALID_CONFIG =
            new ErrorDefinition("INVALID_NOTIFICATION_SOURCE_CONFIG", "Notification source configuration is invalid");
    /** 收件人格式非法。 */
    public static final ErrorDefinition INVALID_RECIPIENT =
            new ErrorDefinition("INVALID_NOTIFICATION_RECIPIENT", "Invalid notification recipient");
    /** 发送通道失败。 */
    public static final ErrorDefinition SEND_FAILED =
            new ErrorDefinition("NOTIFICATION_SEND_FAILED", "Failed to send notification");

    private NotificationPluginErrors() {
    }
}
