package com.cu.identityhub.admin.permission.dto;

/**
 * 创建角色请求。
 *
 * @param code        角色 code
 * @param name        展示名称
 * @param description 描述
 * @author kewen
 * @since 2026-12-10
 */
public record CreateRoleReq(String code, String name, String description) {
}
