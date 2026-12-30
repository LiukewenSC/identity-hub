package com.cu.identityhub.admin.permission.dto;

import java.util.Map;

/**
 * 修改角色请求；code 不可修改，ROLE 类型字典值按需全量替换。
 *
 * @param name        展示名称
 * @param description 描述
 * @param dicts       ROLE 类型字典编码到字符串值映射，null 或省略时保留原值
 * @author kewen
 * @since 2026-12-10
 */
public record UpdateRoleReq(String name, String description, Map<String, String> dicts) {
}
