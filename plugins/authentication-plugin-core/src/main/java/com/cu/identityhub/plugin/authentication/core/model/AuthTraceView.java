package com.cu.identityhub.plugin.authentication.core.model;

/**
 * 认证轨迹的不可变只读视图。
 * 视图不提供 status 与 username、userId、displayName、openId、authSuccess
 * 回填字段，轨迹状态变更必须经宿主回填。插件借此视图只能读取
 * 自身轨迹标识与宿主传入的校验上下文，无法读取或修改上一条认证结果。
 *
 * @param traceId                        一次性认证轨迹 ID
 * @param loginStateId                   轨迹归属的登录态 ID
 * @param authenticationPluginInstanceId 轨迹的认证源实例业务标识
 * @param redirectUri                    发起认证时携带的回调地址
 * @param createdAt                      轨迹创建时间，epoch 秒
 * @param expiresAt                      轨迹过期时间，epoch 秒
 * @author kewen
 * @since 2026-12-06
 */
public record AuthTraceView(
        String traceId,
        String loginStateId,
        String authenticationPluginInstanceId,
        String redirectUri,
        long createdAt,
        long expiresAt) {
}
