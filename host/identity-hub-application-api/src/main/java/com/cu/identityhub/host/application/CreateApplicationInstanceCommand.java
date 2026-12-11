package com.cu.identityhub.host.application;

/**
 * 创建应用实例命令：attributes 为已通过插件 schema 校验的序列化配置。
 *
 * @author kewen
 * @since 2026-12-11
 */
public record CreateApplicationInstanceCommand(
        String applicationPluginInstanceId,
        String applicationPluginId,
        String applicationPluginInstanceKey,
        String name,
        boolean enabled,
        String applicationPluginAttributes,
        Long systemId) {
}
