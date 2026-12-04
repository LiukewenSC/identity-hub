package com.example.logindemo.plugin;

import java.util.List;
import java.util.Optional;

/**
 * Central registry for all authentication plugins.
 * Automatically discovers Spring-managed AuthenticationPlugin beans at startup,
 * and supports dynamic registration for future external JAR loading.
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface PluginRegistry {

    /** 按插件 authId 查找插件；未注册返回空 Optional。 */
    Optional<AuthenticationPlugin> findByAuthId(String authId);

    /** 返回当前已注册的全部插件。 */
    List<AuthenticationPlugin> getAllPlugins();

    /**
     * Register a plugin dynamically (for future external JAR loading).
     */
    void register(AuthenticationPlugin plugin);
}
