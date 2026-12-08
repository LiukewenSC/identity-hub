package com.cu.sso.server.admin.notification.dto;

/**
 * 设置或清空全局默认通知插件请求。
 *
 * @param notificationPluginId 插件标识；null 或空字符串表示清空默认
 * @author kewen
 * @since 2026-12-07
 */
public record SetDefaultNotificationPluginRequest(String notificationPluginId) {
}
