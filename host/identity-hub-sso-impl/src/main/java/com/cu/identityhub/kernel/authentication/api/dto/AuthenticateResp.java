package com.cu.identityhub.kernel.authentication.api.dto;

/**
 * 统一认证端点的成功响应：只暴露身份与流程关联字段，不暴露插件契约内部字段。
 *
 * @param username     用户名
 * @param userId       用户数字 ID
 * @param employeeNo   工号
 * @param displayName  显示名
 * @param traceId      认证轨迹 ID
 * @param loginStateId 登录态 ID
 * @author kewen
 * @since 2026-12-09
 */
public record AuthenticateResp(String username, long userId, String employeeNo,
                                   String displayName, String traceId, String loginStateId) {
}
