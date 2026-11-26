package com.example.logindemo.application;

public interface ApplicationPluginRegistry {

    ApplicationPlugin getPlugin(String pluginId);

    ApplicationPlugin getDefaultPlugin();
}
