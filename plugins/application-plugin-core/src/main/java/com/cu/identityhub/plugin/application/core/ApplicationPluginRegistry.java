package com.cu.identityhub.plugin.application.core;

import java.util.List;
import java.util.Optional;

/**
 * 应用插件中央注册表：启动时自动发现 Spring 管理的 ApplicationPlugin Bean，
 * 并支持未来加载外部 JAR 时的动态注册。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface ApplicationPluginRegistry {

    /** 按插件 applicationPluginId 查找插件；未注册返回空 Optional。 */
    Optional<ApplicationPlugin> findByApplicationPluginId(String applicationPluginId);

    /** 返回当前已注册的全部插件。 */
    List<ApplicationPlugin> getAllPlugins();

    /** 动态注册插件（用于未来加载外部 JAR 的场景）。 */
    void register(ApplicationPlugin plugin);
}
