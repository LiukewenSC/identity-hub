package com.cu.identityhub.admin.authentication.dto;

import java.util.Map;

/**
 * 修改认证源请求：实例标识与插件标识不可修改，启用状态走独立端点。
 *
 * @author kewen
 * @since 2026-12-07
 */
public record UpdateAuthenticationSourceReq(
        String authenticationPluginInstanceId,
        String authenticationPluginId,
        String name,
        Integer securityLevel,
        Integer displayOrder,
        String userFieldMapping,
        Map<String, Object> configValues) {
}
