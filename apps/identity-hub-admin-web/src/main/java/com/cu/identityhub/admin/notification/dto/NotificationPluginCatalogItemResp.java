package com.cu.identityhub.admin.notification.dto;

import com.cu.identityhub.plugin.notification.core.model.NotificationCategory;
import com.cu.identityhub.admin.pluginconfig.PluginConfigSchema;

import java.util.List;

/**
 * 管理面通知插件目录项：插件元数据、支持的类别、schema 状态、当前启用实例和两个默认标记。
 *
 * @param notificationPluginId      插件标识
 * @param displayName               展示名称
 * @param supportedCategories       插件支持的通知类别
 * @param requiresSystemRecipient   系统通知是否需要管理员配置收件人
 * @param schemaStatus              schema 加载状态
 * @param configSchema              解析后的 schema；不可用时为 null
 * @param schemaError               schema 错误说明；可用时为 null
 * @param enabledInstanceId         当前启用实例标识；无启用实例时为 null
 * @param enabledInstanceName       当前启用实例名称；无启用实例时为 null
 * @param defaultUserPlugin         是否为用户通知默认插件
 * @param defaultSystemPlugin       是否为系统通知默认插件
 * @author kewen
 * @since 2026-12-07
 */
public record NotificationPluginCatalogItemResp(
        String notificationPluginId,
        String displayName,
        List<NotificationCategory> supportedCategories,
        boolean requiresSystemRecipient,
        String schemaStatus,
        PluginConfigSchema configSchema,
        String schemaError,
        String enabledInstanceId,
        String enabledInstanceName,
        boolean defaultUserPlugin,
        boolean defaultSystemPlugin) {
}
