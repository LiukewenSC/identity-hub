package com.cu.identityhub.host.permission;

import java.util.Map;

/**
 * 修改角色命令；code 不可修改，字典映射按需全量替换。
 *
 * @param name        展示名称
 * @param description 描述
 * @param dicts       ROLE 类型字典编码到字符串值映射；null 表示保持原值
 * @author kewen
 * @since 2026-12-10
 */
public record UpdateRoleCommand(String name, String description, Map<String, String> dicts) {
}
