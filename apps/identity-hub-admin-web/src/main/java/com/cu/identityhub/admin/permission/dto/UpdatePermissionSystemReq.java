package com.cu.identityhub.admin.permission.dto;

/**
 * 修改权限系统请求；code 不可修改。
 *
 * @param name        展示名称
 * @param description 描述
 * @author kewen
 * @since 2026-12-10
 */
public record UpdatePermissionSystemReq(String name, String description) {
}
