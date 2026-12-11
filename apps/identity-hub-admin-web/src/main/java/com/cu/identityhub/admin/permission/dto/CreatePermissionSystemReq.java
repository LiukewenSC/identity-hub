package com.cu.identityhub.admin.permission.dto;

/**
 * 创建权限系统请求。
 *
 * @param code        权限系统 code
 * @param name        展示名称
 * @param description 描述
 * @author kewen
 * @since 2026-12-10
 */
public record CreatePermissionSystemReq(String code, String name, String description) {
}
