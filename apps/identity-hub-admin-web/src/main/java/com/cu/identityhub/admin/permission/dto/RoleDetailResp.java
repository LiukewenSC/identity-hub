package com.cu.identityhub.admin.permission.dto;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.Map;

/**
 * 角色详情响应：在角色列表响应基础上携带 ROLE 类型有效字典值，仅角色详情查询使用。
 *
 * @param id          角色 ID
 * @param systemId    所属权限系统 ID
 * @param code        角色 code
 * @param name        展示名称
 * @param description 描述
 * @param enabled     是否启用
 * @param createdAt   创建时间，毫秒
 * @param updatedAt   更新时间，毫秒
 * @param dicts       ROLE 类型有效字典值映射
 * @author kewen
 * @since 2026-12-30
 */
public record RoleDetailResp(
        @JsonLongString long id,
        @JsonLongString long systemId,
        String code,
        String name,
        String description,
        boolean enabled,
        long createdAt,
        long updatedAt,
        Map<String, String> dicts) {
}
