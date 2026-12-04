package com.example.logindemo.plugin.impl;

import com.example.logindemo.plugin.AuthenticationPlugin;
import com.example.logindemo.plugin.PluginRegistry;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * PluginRegistry 的默认实现：启动时自动发现 Spring 管理的 AuthenticationPlugin Bean，
 * 并支持未来加载外部 JAR 时的动态注册。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Component
public class DefaultPluginRegistry implements PluginRegistry {

    /** 插件索引：authId -> 插件实例。 */
    private final Map<String, AuthenticationPlugin> pluginsByAuthId = new ConcurrentHashMap<>();

    /** Spring 注入全部 AuthenticationPlugin Bean，并按 authId 建立索引。 */
    public DefaultPluginRegistry(List<AuthenticationPlugin> plugins) {
        for (AuthenticationPlugin plugin : plugins) {
            pluginsByAuthId.put(plugin.authId(), plugin);
        }
    }

    @Override
    public Optional<AuthenticationPlugin> findByAuthId(String authId) {
        return Optional.ofNullable(pluginsByAuthId.get(authId));
    }

    @Override
    public List<AuthenticationPlugin> getAllPlugins() {
        return List.copyOf(pluginsByAuthId.values());
    }

    @Override
    public void register(AuthenticationPlugin plugin) {
        pluginsByAuthId.put(plugin.authId(), plugin);
    }
}
