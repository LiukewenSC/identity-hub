package com.cu.identityhub.host.notification;

/**
 * 修改通知源命令：字段为 null 表示不变更；attributes 为已校验的序列化配置。
 * 身份类字段仅用于不可变校验，不会被写入。
 *
 * @author kewen
 * @since 2026-12-11
 */
public record UpdateNotificationInstanceCommand(
        String requestedNotificationPluginInstanceId,
        String requestedNotificationPluginId,
        String name,
        String notificationPluginAttributes) {
}
