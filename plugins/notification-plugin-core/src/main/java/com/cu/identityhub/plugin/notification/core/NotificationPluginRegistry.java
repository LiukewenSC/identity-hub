package com.cu.identityhub.plugin.notification.core;

import java.util.List;
import java.util.Optional;

/**
 * 通知插件中央注册表：启动时自动发现 Spring 管理的 NotificationPlugin Bean，
 * 并按插件标识建立索引供宿主解析。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface NotificationPluginRegistry {

    /**
     * 按插件标识查找通知插件。
     *
     * @param notificationPluginId 插件标识
     * @return 匹配插件；未注册时返回空 Optional
     */
    Optional<NotificationPlugin> findByNotificationPluginId(String notificationPluginId);

    /**
     * 返回当前已注册的全部通知插件。
     *
     * @return 插件列表
     */
    List<NotificationPlugin> getAllPlugins();

    /**
     * 动态注册通知插件。
     *
     * @param plugin 插件实例
     */
    void register(NotificationPlugin plugin);
}
