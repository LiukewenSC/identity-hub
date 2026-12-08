package com.cu.sso.server.admin.user.dto;

/**
 * 重置密码请求：只接收明文新密码，响应和日志不得回显。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record ResetPasswordRequest(String password) {
}
