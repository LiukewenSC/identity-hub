package com.example.logindemo.application.impl;

import com.example.logindemo.application.ApplicationPlugin;
import com.example.logindemo.application.ApplicationPluginRegistry;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class DefaultApplicationPluginRegistry implements ApplicationPluginRegistry {

    private static final String DEFAULT_PLUGIN_ID = "oauth2";

    private final Map<String, ApplicationPlugin> plugins = new ConcurrentHashMap<>();

    public DefaultApplicationPluginRegistry(List<ApplicationPlugin> pluginList) {
        for (ApplicationPlugin plugin : pluginList) {
            plugins.put(plugin.getPluginId(), plugin);
        }
    }

    @Override
    public ApplicationPlugin getPlugin(String pluginId) {
        return plugins.get(pluginId);
    }

    @Override
    public ApplicationPlugin getDefaultPlugin() {
        return plugins.get(DEFAULT_PLUGIN_ID);
    }
}
