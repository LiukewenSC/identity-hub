package com.example.logindemo.application;

/**
 * 应用插件注册表：按 pluginId 查找应用插件，默认插件为 oauth2。
 *
 * @author kewen
 * @since 2026-11-26
 */
public interface ApplicationPluginRegistry {

    /** 按 pluginId 返回插件；未注册返回 null。当前全仓无调用方，属预留接口。 */
    ApplicationPlugin getPlugin(String pluginId);

    /** 返回默认插件（oauth2）；fetch_result 用它生成 CSRD。 */
    ApplicationPlugin getDefaultPlugin();
}
