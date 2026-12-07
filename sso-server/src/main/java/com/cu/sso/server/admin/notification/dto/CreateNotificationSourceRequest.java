package com.cu.sso.server.admin.notification.dto;

import java.util.Map;

/**
 * 创建通知源请求：宿主字段 + 插件 schema 驱动的配置值。
 * 创建接口不接收启用参数，服务端始终以禁用状态落库。
 *
 * @param notificationPluginInstanceId 实例业务标识
 * @param notificationPluginId         插件标识
 * @param name                         实例名称
 * @param configValues                 插件配置值
 * @author kewen
 * @since 2026-12-07
 */
public record CreateNotificationSourceRequest(
        String notificationPluginInstanceId,
        String notificationPluginId,
        String name,
        Map<String, Object> configValues) {
}
