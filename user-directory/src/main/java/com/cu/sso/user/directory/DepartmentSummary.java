package com.cu.sso.user.directory;

import com.cu.sso.core.json.JsonLongString;

/**
 * 部门扁平视图：供用户表单选择和部门列表展示。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record DepartmentSummary(
        @JsonLongString long id,
        String deptCode,
        String name,
        @JsonLongString Long parentId,
        int sortOrder,
        boolean archived,
        int userCount) {
}
