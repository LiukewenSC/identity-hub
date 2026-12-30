package com.cu.identityhub.admin.department.dto;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.Map;

/**
 * 修改部门请求：字段为空时保留原值，部门编码不可修改，DEPT 类型字典值按需全量替换。
 *
 * @param dicts DEPT 类型字典编码到字符串值映射，null 或省略时保留原值
 * @author kewen
 * @since 2026-12-08
 */
public record UpdateDepartmentReq(
        String name,
        @JsonLongString Long parentId,
        Integer sortOrder,
        Map<String, String> dicts) {
}
