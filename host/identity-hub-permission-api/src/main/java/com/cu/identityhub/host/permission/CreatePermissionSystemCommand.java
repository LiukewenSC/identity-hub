package com.cu.identityhub.host.permission;

/**
 * 创建权限系统命令。
 *
 * @param code        权限系统 code
 * @param name        展示名称
 * @param description 描述
 * @author kewen
 * @since 2026-12-10
 */
public record CreatePermissionSystemCommand(String code, String name, String description) {
}
