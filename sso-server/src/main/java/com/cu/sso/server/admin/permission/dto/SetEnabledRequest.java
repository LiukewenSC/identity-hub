package com.cu.sso.server.admin.permission.dto;

/**
 * 启停权限系统、角色或功能的请求。
 *
 * @param enabled 是否启用
 * @author kewen
 * @since 2026-12-10
 */
public record SetEnabledRequest(Boolean enabled) {
}
