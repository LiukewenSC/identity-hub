package com.cu.identityhub.host.userdirectory;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 用户与部门的归属关系：主部门或兼职部门。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record DepartmentAssignment(
        @JsonLongString long deptId,
        String deptCode,
        String deptName,
        boolean primary) {
}
