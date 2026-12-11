package com.cu.identityhub.host.authentication;

/**
 * 创建认证源命令：attributes 为已通过插件 schema 校验的序列化配置。
 *
 * @author kewen
 * @since 2026-12-11
 */
public record CreateAuthenticationSourceCommand(
        String authenticationPluginInstanceId,
        String authenticationPluginId,
        String name,
        int securityLevel,
        int displayOrder,
        boolean enabled,
        String userFieldMapping,
        String authPluginAttributes) {
}
