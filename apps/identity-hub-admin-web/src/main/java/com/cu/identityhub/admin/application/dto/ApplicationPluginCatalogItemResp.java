package com.cu.identityhub.admin.application.dto;

import com.cu.identityhub.admin.pluginconfig.PluginConfigSchema;

/**
 * 管理面应用插件目录项：插件元数据 + 配置 schema 加载状态。
 * @author kewen
 * @since 2026-12-07
 */
public record ApplicationPluginCatalogItemResp(
        String applicationPluginId,
        String displayName,
        String schemaStatus,
        PluginConfigSchema configSchema,
        String schemaError) {
}
