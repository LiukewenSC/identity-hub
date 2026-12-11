package com.cu.identityhub.admin.authentication.dto;

import java.util.Map;

/**
 * 管理面认证源详情：非密钥字段值 + 密钥字段配置状态，不包含原始 attributes。
 *
 * @author kewen
 * @since 2026-12-07
 */
public record AuthenticationSourceDetailResp(
        String authenticationPluginInstanceId,
        String authenticationPluginId,
        String name,
        String pluginDisplayName,
        String authType,
        boolean pluginAvailable,
        boolean enabled,
        int securityLevel,
        int displayOrder,
        String userFieldMapping,
        Map<String, Object> configValues,
        Map<String, Boolean> secretStates) {
}
