package com.cu.identityhub.plugin.notification.core.model;

/**
 * 通知插件实例的不可变只读视图：插件仅通过此视图读取自身配置，
 * 不持有可写权限，也无法修改宿主的通知实例配置行。
 *
 * <p>视图不含 enabled、默认标记等宿主专有字段，插件不得据此自行决定是否启用。</p>
 *
 * @param notificationPluginInstanceId 实例业务标识
 * @param notificationPluginId         绑定的通知插件 ID
 * @param name                         实例展示名称
 * @param attributes                   插件私有配置 JSON
 * @author kewen
 * @since 2026-12-07
 */
public record NotificationPluginInstanceView(
        String notificationPluginInstanceId,
        String notificationPluginId,
        String name,
        String attributes) {
}
