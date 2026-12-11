package com.cu.identityhub.admin.department.dto;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 创建部门请求：编码不可修改，parentId 为空时挂在根部门下。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record CreateDepartmentReq(
        String deptCode,
        String name,
        @JsonLongString Long parentId,
        Integer sortOrder) {
}
