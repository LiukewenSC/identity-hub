package com.cu.identityhub.host.permission;

/**
 * 修改角色命令；code 不可修改。
 *
 * @param name        展示名称
 * @param description 描述
 * @author kewen
 * @since 2026-12-10
 */
public record UpdateRoleCommand(String name, String description) {
}
