package com.cu.sso.user.directory;

/**
 * 部门扁平视图：供用户表单选择和部门列表展示。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record DepartmentSummary(
        long id,
        String deptCode,
        String name,
        long parentId,
        int sortOrder,
        boolean archived,
        int userCount) {
}
