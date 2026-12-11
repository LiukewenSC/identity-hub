package com.cu.identityhub.admin.notification.dto;

/**
 * 管理面通知源列表项，不包含任何插件私有配置值。
 *
 * @param notificationPluginInstanceId 实例业务标识
 * @param notificationPluginId         插件标识
 * @param name                         实例名称
 * @param pluginDisplayName            插件展示名称；插件未加载时为 null
 * @param pluginAvailable              插件是否已加载
 * @param enabled                      是否启用
 * @author kewen
 * @since 2026-12-07
 */
public record NotificationSourceSummaryResp(
        String notificationPluginInstanceId,
        String notificationPluginId,
        String name,
        String pluginDisplayName,
        boolean pluginAvailable,
        boolean enabled) {
}
