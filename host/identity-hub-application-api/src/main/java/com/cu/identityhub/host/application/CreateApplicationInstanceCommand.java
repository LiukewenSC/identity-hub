package com.cu.identityhub.host.application;

/**
 * 创建应用实例命令：attributes 为已通过插件 schema 校验的序列化配置。
 * requireSecondAuth 是宿主登录策略字段，由管理面显式传入（未声明时为 false），
 * 不得放入 attributes 成为插件配置值。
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
        boolean requireSecondAuth,
        String applicationPluginAttributes,
        Long systemId,
        Long iconFileId) {
}
