package com.cu.identityhub.admin.authentication.dto;

/**
 * 管理面认证源列表项，不包含任何插件私有配置值。
 *
 * @author kewen
 * @since 2026-12-07
 */
public record AuthenticationSourceSummaryResp(
        String authenticationPluginInstanceId,
        String authenticationPluginId,
        String name,
        String pluginDisplayName,
        String authType,
        boolean pluginAvailable,
        boolean enabled,
        int securityLevel,
        int displayOrder,
        String userFieldMapping) {
}
