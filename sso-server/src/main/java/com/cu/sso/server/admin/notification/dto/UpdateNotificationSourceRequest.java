package com.cu.sso.server.admin.notification.dto;

import java.util.Map;

/**
 * 修改通知源请求：实例标识与插件标识不可修改，启用状态走独立端点。
 *
 * @param notificationPluginInstanceId 实例业务标识；提供时必须与原值一致
 * @param notificationPluginId         插件标识；提供时必须与原值一致
 * @param name                         实例名称
 * @param configValues                 插件配置值
 * @author kewen
 * @since 2026-12-07
 */
public record UpdateNotificationSourceRequest(
        String notificationPluginInstanceId,
        String notificationPluginId,
        String name,
        Map<String, Object> configValues) {
}
