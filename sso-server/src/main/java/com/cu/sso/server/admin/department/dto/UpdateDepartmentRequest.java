package com.cu.sso.server.admin.department.dto;

import com.cu.sso.core.json.JsonLongString;

/**
 * 修改部门请求：字段为空时保留原值，部门编码不可修改。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record UpdateDepartmentRequest(
        String name,
        @JsonLongString Long parentId,
        Integer sortOrder) {
}
