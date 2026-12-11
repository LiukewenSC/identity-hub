package com.cu.identityhub.host.authentication;

/**
 * 修改认证源命令：数值与字符串字段为 null 表示不变更；attributes 为已校验的序列化配置。
 * 身份类字段仅用于不可变校验，不会被写入。
 *
 * @author kewen
 * @since 2026-12-11
 */
public record UpdateAuthenticationSourceCommand(
        String requestedAuthenticationPluginInstanceId,
        String requestedAuthenticationPluginId,
        String name,
        Integer securityLevel,
        Integer displayOrder,
        String userFieldMapping,
        String authPluginAttributes) {
}
