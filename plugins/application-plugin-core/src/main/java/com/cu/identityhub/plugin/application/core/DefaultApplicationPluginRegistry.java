package com.cu.identityhub.plugin.application.core;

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

    /** 按插件标识查找注册插件；空白标识直接返回空。 */
    @Override
    public Optional<ApplicationPlugin> findByApplicationPluginId(String applicationPluginId) {
        if (applicationPluginId == null || applicationPluginId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(pluginsByApplicationPluginId.get(applicationPluginId));
    }

    /** 返回当前已注册插件的只读快照。 */
    @Override
    public List<ApplicationPlugin> getAllPlugins() {
        return List.copyOf(pluginsByApplicationPluginId.values());
    }

    /** 注册或覆盖同 applicationPluginId 的插件。 */
    @Override
    public void register(ApplicationPlugin plugin) {
        // applicationPluginId 是应用实例到插件实现的关联键，同一 ID 后注册的实例会覆盖前者。
        pluginsByApplicationPluginId.put(plugin.applicationPluginId(), plugin);
    }
}
