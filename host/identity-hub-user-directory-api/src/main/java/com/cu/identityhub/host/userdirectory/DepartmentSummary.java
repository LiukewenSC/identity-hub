package com.cu.identityhub.host.userdirectory;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 部门扁平视图：供用户表单选择和部门列表展示，包含关联用户数、
 * 直接主部门人数和含下级主部门人数。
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
        int userCount,
        int primaryUserCount,
        int subtreePrimaryUserCount) {
}
