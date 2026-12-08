package com.cu.sso.server.admin.application.dto;

import java.util.Map;

/**
 * 管理面应用实例详情：非密钥字段值 + 密钥字段配置状态，不包含原始 attributes。
 * @author kewen
 * @since 2026-12-07
 */
public record ApplicationPluginInstanceDetail(
        String applicationPluginInstanceId,
        String applicationPluginId,
        String applicationPluginInstanceKey,
        String name,
        String pluginDisplayName,
        boolean pluginAvailable,
        boolean enabled,
        boolean defaultApplication,
        Map<String, Object> configValues,
        Map<String, Boolean> secretStates) {
}
