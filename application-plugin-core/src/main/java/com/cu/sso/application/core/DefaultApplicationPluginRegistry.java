package com.cu.sso.application.core;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ApplicationPluginRegistry 的默认实现：按 applicationPluginId 索引插件实例。
 * 纯 Java 实现，宿主负责收集插件并注册进来。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class DefaultApplicationPluginRegistry implements ApplicationPluginRegistry {

    /** 插件索引：applicationPluginId -> 插件实例。 */
    private final Map<String, ApplicationPlugin> pluginsByApplicationPluginId = new ConcurrentHashMap<>();

    /** 以初始插件列表构造注册表。 */
    public DefaultApplicationPluginRegistry(List<ApplicationPlugin> plugins) {
        plugins.forEach(this::register);
    }

    @Override
    public Optional<ApplicationPlugin> findByApplicationPluginId(String applicationPluginId) {
        if (applicationPluginId == null || applicationPluginId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(pluginsByApplicationPluginId.get(applicationPluginId));
    }

    @Override
    public List<ApplicationPlugin> getAllPlugins() {
        return List.copyOf(pluginsByApplicationPluginId.values());
    }

    @Override
    public void register(ApplicationPlugin plugin) {
        // applicationPluginId 是应用实例到插件实现的关联键，同一 ID 后注册的实例会覆盖前者。
        pluginsByApplicationPluginId.put(plugin.applicationPluginId(), plugin);
    }
}
