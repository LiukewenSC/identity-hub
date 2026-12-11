package com.cu.sso.server.admin.authentication.dto;

import com.cu.sso.server.admin.pluginconfig.PluginConfigSchema;

/**
 * 管理面插件目录项：插件元数据 + 配置 schema 加载状态。
 *
 * @author kewen
 * @since 2026-12-07
 */
public record PluginCatalogItemResp(
        String authenticationPluginId,
        String displayName,
        String authType,
        boolean supportFirstAuth,
        String schemaStatus,
        PluginConfigSchema configSchema,
        String schemaError) {
}
