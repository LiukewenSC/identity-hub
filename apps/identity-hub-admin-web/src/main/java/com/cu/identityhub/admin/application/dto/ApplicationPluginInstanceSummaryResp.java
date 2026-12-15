package com.cu.identityhub.admin.application.dto;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 管理面应用实例列表项，不包含任何插件私有配置值或密钥。
 * @author kewen
 * @since 2026-12-07
 */
public record ApplicationPluginInstanceSummaryResp(
        String applicationPluginInstanceId,
        String applicationPluginId,
        String applicationPluginInstanceKey,
        String name,
        String pluginDisplayName,
        boolean pluginAvailable,
        boolean enabled,
        boolean requireSecondAuth,
        @JsonLongString Long systemId,
        @JsonLongString Long iconFileId) {
}
