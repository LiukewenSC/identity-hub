package com.cu.identityhub.plugin.authentication.core;

import java.util.List;
import java.util.Optional;

/**
 * 认证插件中央注册表：启动时自动发现 Spring 管理的 AuthenticationPlugin Bean，
 * 并支持未来加载外部 JAR 时的动态注册。
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface PluginRegistry {

    /** 按插件 authenticationPluginId 查找插件；未注册返回空 Optional。 */
    Optional<AuthenticationPlugin> findByAuthenticationPluginId(String authenticationPluginId);

    /** 返回当前已注册的全部插件。 */
    List<AuthenticationPlugin> getAllPlugins();

    /** 动态注册插件（用于未来加载外部 JAR 的场景）。 */
    void register(AuthenticationPlugin plugin);
}
