package com.cu.sso.server.admin.authentication.dto;

/**
 * 管理面认证源列表项，不包含任何插件私有配置值。
 */
public record AuthenticationSourceSummary(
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
