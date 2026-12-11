package com.cu.identityhub.admin.notification.dto;

import java.util.Map;

/**
 * 管理面通知源详情：非密钥字段值 + 密钥字段配置状态，不包含原始 attributes。
 *
 * @param notificationPluginInstanceId 实例业务标识
 * @param notificationPluginId         插件标识
 * @param name                         实例名称
 * @param pluginDisplayName            插件展示名称；插件未加载时为 null
 * @param pluginAvailable              插件是否已加载
 * @param enabled                      是否启用
 * @param configValues                 schema 声明的非密钥字段值
 * @param secretStates                 schema 声明的密钥字段配置状态
 * @author kewen
 * @since 2026-12-07
 */
public record NotificationSourceDetailResp(
        String notificationPluginInstanceId,
        String notificationPluginId,
        String name,
        String pluginDisplayName,
        boolean pluginAvailable,
        boolean enabled,
        Map<String, Object> configValues,
        Map<String, Boolean> secretStates) {
}
