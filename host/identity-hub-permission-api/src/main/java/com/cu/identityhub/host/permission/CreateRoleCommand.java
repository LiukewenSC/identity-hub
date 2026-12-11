package com.cu.identityhub.host.permission;

/**
 * 创建角色命令。
 *
 * @param code        角色 code
 * @param name        展示名称
 * @param description 描述
 * @author kewen
 * @since 2026-12-10
 */
public record CreateRoleCommand(String code, String name, String description) {
}
