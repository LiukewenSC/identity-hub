package com.cu.sso.server.notification;

import com.cu.sso.notification.core.model.NotificationMessage;

/**
 * 通知发送请求：插件标识可为空，为空时使用全局默认通知插件。
 *
 * @param notificationPluginId 通知插件标识；为空表示使用默认插件
 * @param message              待发送消息
 * @author kewen
 * @since 2026-12-07
 */
public record NotificationRequest(String notificationPluginId, NotificationMessage message) {
}
