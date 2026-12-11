package com.cu.identityhub.host.notification;

/**
 * 通知全局设置读模型：用户默认插件、系统默认插件与系统收件人。
 *
 * @author kewen
 * @since 2026-12-11
 */
public record NotificationSettings(
        String defaultUserNotificationPluginId,
        String defaultSystemNotificationPluginId,
        String defaultSystemNotificationRecipient) {
}
