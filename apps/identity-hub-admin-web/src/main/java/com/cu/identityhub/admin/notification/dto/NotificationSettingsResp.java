package com.cu.identityhub.admin.notification.dto;

/**
 * 通知全局设置视图。
 *
 * @param defaultUserNotificationPluginId   用户通知默认插件标识；未设置时为 null
 * @param defaultSystemNotificationPluginId 系统通知默认插件标识；未设置时为 null
 * @param defaultSystemNotificationRecipient 系统通知收件人；未配置时为 null
 * @author kewen
 * @since 2026-12-07
 */
public record NotificationSettingsResp(
        String defaultUserNotificationPluginId,
        String defaultSystemNotificationPluginId,
        String defaultSystemNotificationRecipient) {
}
