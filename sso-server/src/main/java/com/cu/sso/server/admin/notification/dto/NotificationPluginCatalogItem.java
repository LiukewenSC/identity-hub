package com.cu.sso.server.admin.notification.dto;

import com.cu.sso.server.admin.pluginconfig.PluginConfigSchema;

/**
 * 管理面通知插件目录项：插件元数据、schema 状态、当前启用实例和默认标记。
 *
 * @param notificationPluginId 插件标识
 * @param displayName          展示名称
 * @param schemaStatus         schema 加载状态
 * @param configSchema         解析后的 schema；不可用时为 null
 * @param schemaError          schema 错误说明；可用时为 null
 * @param enabledInstanceId    当前启用实例标识；无启用实例时为 null
 * @param enabledInstanceName  当前启用实例名称；无启用实例时为 null
 * @param defaultPlugin        是否为全局默认插件
 * @author kewen
 * @since 2026-12-07
 */
public record NotificationPluginCatalogItem(
        String notificationPluginId,
        String displayName,
        String schemaStatus,
        PluginConfigSchema configSchema,
        String schemaError,
        String enabledInstanceId,
        String enabledInstanceName,
        boolean defaultPlugin) {
}
