package com.cu.sso.user.directory;

/**
 * 部门详情：包含编码、父部门、排序、归档状态和用户数。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record DepartmentDetail(
        long id,
        String deptCode,
        String name,
        long parentId,
        int sortOrder,
        boolean archived,
        int userCount,
        long createdAt,
        long updatedAt) {
}
