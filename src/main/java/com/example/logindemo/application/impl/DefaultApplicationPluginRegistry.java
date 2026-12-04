package com.example.logindemo.application.impl;

import com.example.logindemo.application.ApplicationPlugin;
import com.example.logindemo.application.ApplicationPluginRegistry;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 应用插件注册表的默认实现：启动时把全部 ApplicationPlugin Bean
 * 按 pluginId 建立索引，默认插件固定为 oauth2。
 *
 * @author kewen
 * @since 2026-11-26
 */
@Component
public class DefaultApplicationPluginRegistry implements ApplicationPluginRegistry {

    /** 默认插件 ID，与 OAuth2ApplicationPlugin.getPluginId() 对应。 */
    private static final String DEFAULT_PLUGIN_ID = "oauth2";

    /** 插件索引：pluginId -> 应用插件。 */
    private final Map<String, ApplicationPlugin> plugins = new ConcurrentHashMap<>();

    /** Spring 注入全部 ApplicationPlugin Bean，并按 pluginId 建立索引。 */
    public DefaultApplicationPluginRegistry(List<ApplicationPlugin> pluginList) {
        for (ApplicationPlugin plugin : pluginList) {
            plugins.put(plugin.getPluginId(), plugin);
        }
    }

    /** 未注册的 pluginId 返回 null。 */
    @Override
    public ApplicationPlugin getPlugin(String pluginId) {
        return plugins.get(pluginId);
    }

    @Override
    public ApplicationPlugin getDefaultPlugin() {
        return plugins.get(DEFAULT_PLUGIN_ID);
    }
}
