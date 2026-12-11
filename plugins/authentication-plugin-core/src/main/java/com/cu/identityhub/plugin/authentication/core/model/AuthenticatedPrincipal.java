package com.cu.identityhub.plugin.authentication.core.model;

/**
 * 认证产出的本地账号引用：跨插件边界传递数字用户 ID、工号、用户名和显示名，
 * 不携带口令散列与账号启停状态等宿主内部字段。
 *
 * @param userId      本地用户数字 ID
 * @param employeeNo  对外稳定工号
 * @param username    登录用户名
 * @param displayName 显示名
 * @author kewen
 * @since 2026-12-06
 */
public record AuthenticatedPrincipal(long userId, String employeeNo, String username, String displayName) {
}
