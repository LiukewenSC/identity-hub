package com.cu.sso.server.admin.notification.dto;

/**
 * 通知全局设置视图。
 *
 * @param defaultNotificationPluginId 默认通知插件标识；未设置时为 null
 * @author kewen
 * @since 2026-12-07
 */
public record NotificationSettingsView(String defaultNotificationPluginId) {
}
