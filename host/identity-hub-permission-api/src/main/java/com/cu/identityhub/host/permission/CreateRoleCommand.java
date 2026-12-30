package com.cu.identityhub.host.permission;

import java.util.Map;

/**
 * 创建角色命令：可同时携带 ROLE 类型扩展字典值。
 *
 * @param code        角色 code
 * @param name        展示名称
 * @param description 描述
 * @param dicts       ROLE 类型字典编码到字符串值映射；null 表示不写字典值
 * @author kewen
 * @since 2026-12-10
 */
public record CreateRoleCommand(String code, String name, String description, Map<String, String> dicts) {
}
