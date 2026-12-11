package com.cu.identityhub.plugin.notification.core;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * NotificationPluginRegistry 的默认实现：按 notificationPluginId 索引插件实例。
 * 纯 Java 实现，宿主负责收集插件并注册进来。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class DefaultNotificationPluginRegistry implements NotificationPluginRegistry {

    /** 插件索引：notificationPluginId -> 插件实例。 */
    private final Map<String, NotificationPlugin> pluginsByNotificationPluginId = new ConcurrentHashMap<>();

    /**
     * 以初始插件列表构造注册表。
     *
     * @param plugins 初始插件列表
     */
    public DefaultNotificationPluginRegistry(List<NotificationPlugin> plugins) {
        plugins.forEach(this::register);
    }

    @Override
    public Optional<NotificationPlugin> findByNotificationPluginId(String notificationPluginId) {
        return Optional.ofNullable(pluginsByNotificationPluginId.get(notificationPluginId));
    }

    @Override
    public List<NotificationPlugin> getAllPlugins() {
        return List.copyOf(pluginsByNotificationPluginId.values());
    }

    @Override
    public void register(NotificationPlugin plugin) {
        // 一个既不能发用户通知也不能发系统通知的插件没有可用的发送入口，属于装配错误，直接拒绝。
        if (!(plugin instanceof UserNotificationPlugin)
                && !(plugin instanceof SystemNotificationPlugin)) {
            throw new IllegalArgumentException(
                    "Notification plugin must implement user or system notification capability");
        }
        // notificationPluginId 是通知源实例到插件实现的关联键，同一 ID 后注册的实例会覆盖前者。
        pluginsByNotificationPluginId.put(plugin.notificationPluginId(), plugin);
    }
}
