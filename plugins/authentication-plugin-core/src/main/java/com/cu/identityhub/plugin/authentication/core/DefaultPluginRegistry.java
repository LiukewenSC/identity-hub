package com.cu.identityhub.plugin.authentication.core;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * PluginRegistry 的默认实现：按 authenticationPluginId 索引插件实例。
 * 纯 Java 实现，宿主负责收集插件并注册进来。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class DefaultPluginRegistry implements PluginRegistry {

    /** 插件索引：authenticationPluginId -> 插件实例。 */
    private final Map<String, AuthenticationPlugin> pluginsByAuthenticationPluginId = new ConcurrentHashMap<>();

    /** 以初始插件列表构造注册表。 */
    public DefaultPluginRegistry(List<AuthenticationPlugin> plugins) {
        plugins.forEach(this::register);
    }

    @Override
    public Optional<AuthenticationPlugin> findByAuthenticationPluginId(String authenticationPluginId) {
        return Optional.ofNullable(pluginsByAuthenticationPluginId.get(authenticationPluginId));
    }

    @Override
    public List<AuthenticationPlugin> getAllPlugins() {
        return List.copyOf(pluginsByAuthenticationPluginId.values());
    }

    @Override
    public void register(AuthenticationPlugin plugin) {
        // authenticationPluginId 是认证源实例到插件实现的关联键，同一 ID 后注册的实例会覆盖前者。
        pluginsByAuthenticationPluginId.put(plugin.authenticationPluginId(), plugin);
    }
}
