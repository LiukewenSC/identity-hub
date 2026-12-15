package com.cu.identityhub.admin.application.dto;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.Map;

/**
 * 管理面应用实例详情：非密钥字段值 + 密钥字段配置状态，不包含原始 attributes。
 * @author kewen
 * @since 2026-12-07
 */
public record ApplicationPluginInstanceDetailResp(
        String applicationPluginInstanceId,
        String applicationPluginId,
        String applicationPluginInstanceKey,
        String name,
        String pluginDisplayName,
        boolean pluginAvailable,
        boolean enabled,
        boolean requireSecondAuth,
        @JsonLongString Long systemId,
        @JsonLongString Long iconFileId,
        Map<String, Object> configValues,
        Map<String, Boolean> secretStates) {
}
