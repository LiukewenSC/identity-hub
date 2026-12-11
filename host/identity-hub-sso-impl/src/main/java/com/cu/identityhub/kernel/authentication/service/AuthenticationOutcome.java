package com.cu.identityhub.kernel.authentication.service;

import com.cu.identityhub.plugin.authentication.core.model.AuthResult;

/**
 * 宿主侧认证完成结局：插件答案与宿主轨迹上下文的组合。
 * traceId/loginStateId 源自完成服务已加载的认证轨迹，不经插件结果回填，
 * 插件不可见、不可伪造；仅供宿主 Controller 组装响应与跳转参数。
 *
 * @param result       插件认证结果
 * @param traceId      认证轨迹 ID
 * @param loginStateId 登录态 ID
 * @author kewen
 * @since 2026-12-10
 */
public record AuthenticationOutcome(AuthResult result, String traceId, String loginStateId) {
}
