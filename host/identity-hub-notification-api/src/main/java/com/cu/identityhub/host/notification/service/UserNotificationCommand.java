package com.cu.identityhub.host.notification.service;

import com.cu.identityhub.plugin.notification.core.model.UserNotificationMessage;

/**
 * 用户通知发送请求：插件标识可为空，为空时使用用户通知默认插件。
 *
 * @param notificationPluginId 通知插件标识；为空表示使用用户通知默认插件
 * @param message              用户通知消息
 * @author kewen
 * @since 2026-12-08
 */
public record UserNotificationCommand(String notificationPluginId, UserNotificationMessage message) {
}
