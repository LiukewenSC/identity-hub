package com.cu.sso.server.admin.notification.dto;

/**
 * 设置或清空系统通知默认插件请求。
 *
 * @param notificationPluginId 插件标识；null 或空字符串表示清空系统默认和收件人
 * @param recipient            系统通知收件人；插件要求收件人时必填
 * @author kewen
 * @since 2026-12-08
 */
public record SetDefaultSystemNotificationPluginRequest(
        String notificationPluginId,
        String recipient) {
}
