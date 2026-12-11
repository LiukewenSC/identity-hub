package com.cu.identityhub.host.notification;

/**
 * 创建通知源命令：attributes 为已通过插件 schema 校验的序列化配置。
 *
 * @author kewen
 * @since 2026-12-11
 */
public record CreateNotificationInstanceCommand(
        String notificationPluginInstanceId,
        String notificationPluginId,
        String name,
        String notificationPluginAttributes) {
}
