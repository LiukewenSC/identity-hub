package com.cu.identityhub.admin.authentication.dto;

import java.util.Map;

/**
 * 创建认证源请求：宿主字段 + 插件 schema 驱动的配置值。
 *
 * @author kewen
 * @since 2026-12-07
 */
public record CreateAuthenticationSourceReq(
        String authenticationPluginInstanceId,
        String authenticationPluginId,
        String name,
        Integer securityLevel,
        Integer displayOrder,
        Boolean enabled,
        String userFieldMapping,
        Map<String, Object> configValues) {
}
