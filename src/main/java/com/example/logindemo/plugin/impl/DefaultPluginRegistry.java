package com.example.logindemo.plugin.impl;

import com.example.logindemo.plugin.AuthenticationPlugin;
import com.example.logindemo.plugin.PluginRegistry;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Default implementation of PluginRegistry.
 * Automatically discovers Spring-managed AuthenticationPlugin beans at startup,
 * and supports dynamic registration for future external JAR loading.
 */
@Component
public class DefaultPluginRegistry implements PluginRegistry {

    private final Map<String, AuthenticationPlugin> pluginsByAuthId = new ConcurrentHashMap<>();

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
