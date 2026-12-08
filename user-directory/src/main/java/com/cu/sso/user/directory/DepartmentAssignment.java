package com.cu.sso.user.directory;

/**
 * 用户与部门的归属关系：主部门或兼职部门。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record DepartmentAssignment(
        long deptId,
        String deptCode,
        String deptName,
        boolean primary) {
}
