package com.cu.identityhub.admin.authentication.dto;

import com.cu.identityhub.admin.pluginconfig.PluginConfigSchema;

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
        boolean supportSecondAuth,
        String schemaStatus,
        PluginConfigSchema configSchema,
        String schemaError) {
}
