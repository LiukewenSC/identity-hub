package com.example.logindemo.plugin;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Central registry for all authentication plugins.
 * Automatically discovers Spring-managed AuthenticationPlugin beans at startup,
 * and supports dynamic registration for future external JAR loading.
 */
@Component
public class PluginRegistry {

    private final Map<String, AuthenticationPlugin> pluginsByAuthId = new ConcurrentHashMap<>();

    public PluginRegistry(List<AuthenticationPlugin> plugins) {
        for (AuthenticationPlugin plugin : plugins) {
            pluginsByAuthId.put(plugin.authId(), plugin);
        }
    }

    public Optional<AuthenticationPlugin> findByAuthId(String authId) {
        return Optional.ofNullable(pluginsByAuthId.get(authId));
    }

    public List<AuthenticationPlugin> getAllPlugins() {
        return List.copyOf(pluginsByAuthId.values());
    }

    /**
     * Register a plugin dynamically (for future external JAR loading).
     */
    public void register(AuthenticationPlugin plugin) {
        pluginsByAuthId.put(plugin.authId(), plugin);
    }
}
