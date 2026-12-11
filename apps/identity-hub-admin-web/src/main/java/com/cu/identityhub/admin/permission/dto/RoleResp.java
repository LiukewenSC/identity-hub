package com.cu.identityhub.admin.permission.dto;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 角色视图响应。
 *
 * @param id          角色 ID
 * @param systemId    所属权限系统 ID
 * @param code        角色 code
 * @param name        展示名称
 * @param description 描述
 * @param enabled     是否启用
 * @param createdAt   创建时间，毫秒
 * @param updatedAt   更新时间，毫秒
 * @author kewen
 * @since 2026-12-10
 */
public record RoleResp(
        @JsonLongString long id,
        @JsonLongString long systemId,
        String code,
        String name,
        String description,
        boolean enabled,
        long createdAt,
        long updatedAt) {
}
