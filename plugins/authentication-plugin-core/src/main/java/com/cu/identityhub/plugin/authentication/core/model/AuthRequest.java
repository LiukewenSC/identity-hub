package com.cu.identityhub.plugin.authentication.core.model;

/**
 * 密码型内联认证请求：{@code InlineAuthenticationPlugin.authenticate()} 的认证输入。
 *
 * @param traceId                         认证轨迹 ID，仍与轨迹表中的轨迹使用一致
 * @param authenticationPluginInstanceView 当前认证实例视图
 * @param username                        用户名
 * @param password                        密码明文，仅在内存中短暂存在
 * @author kewen
 * @since 2026-09-25
 */
public record AuthRequest(
        String traceId,
        AuthenticationPluginInstanceView authenticationPluginInstanceView,
        String username,
        String password) {
}
