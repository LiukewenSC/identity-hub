package com.cu.identityhub.admin.permission.dto;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 权限系统视图响应。
 *
 * @param id          权限系统 ID
 * @param code        权限系统 code
 * @param name        展示名称
 * @param description 描述
 * @param builtin     是否为内置系统
 * @param enabled     是否启用
 * @param createdAt   创建时间，毫秒
 * @param updatedAt   更新时间，毫秒
 * @author kewen
 * @since 2026-12-10
 */
public record PermissionSystemResp(
        @JsonLongString long id,
        String code,
        String name,
        String description,
        boolean builtin,
        boolean enabled,
        long createdAt,
        long updatedAt) {
}
