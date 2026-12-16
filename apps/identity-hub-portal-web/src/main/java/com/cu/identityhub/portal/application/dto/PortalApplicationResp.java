package com.cu.identityhub.portal.application.dto;

/**
 * 门户应用列表项：只暴露名称与插件类型，不包含图标引用、任何协议配置、密钥或存储地址。
 *
 * @param applicationPluginInstanceId 应用实例业务标识
 * @param name 应用实例展示名称
 * @param applicationPluginId 所属应用插件标识
 * @param pluginDisplayName 所属应用插件展示名（插件已加载时）
 * @param launchable 是否支持门户启动跳转（由所属插件判定，只表达可否点击，不代表启动目标地址）
 * @author kewen
 * @since 2026-12-11
 */
public record PortalApplicationResp(String applicationPluginInstanceId, String name,
                                    String applicationPluginId, String pluginDisplayName,
                                    boolean launchable) {
}
