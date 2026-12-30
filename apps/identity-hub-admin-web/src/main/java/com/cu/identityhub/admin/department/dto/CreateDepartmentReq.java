package com.cu.identityhub.admin.department.dto;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.Map;

/**
 * 创建部门请求：编码不可修改，parentId 为空时挂在根部门下，可携带 DEPT 类型字典值。
 *
 * @param dicts DEPT 类型字典编码到字符串值映射，可选
 * @author kewen
 * @since 2026-12-08
 */
public record CreateDepartmentReq(
        String deptCode,
        String name,
        @JsonLongString Long parentId,
        Integer sortOrder,
        Map<String, String> dicts) {
}
