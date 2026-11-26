package com.example.logindemo.plugin;

import java.util.List;
import java.util.Optional;

/**
 * Central registry for all authentication plugins.
 * Automatically discovers Spring-managed AuthenticationPlugin beans at startup,
 * and supports dynamic registration for future external JAR loading.
 */
public interface PluginRegistry {

    Optional<AuthenticationPlugin> findByAuthId(String authId);

    List<AuthenticationPlugin> getAllPlugins();

    /**
     * Register a plugin dynamically (for future external JAR loading).
     */
    void register(AuthenticationPlugin plugin);
}
