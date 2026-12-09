package com.cu.sso.user.directory;

import com.cu.sso.core.json.JsonLongString;

/**
 * 部门详情：包含编码、父部门、排序、归档状态和用户数。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record DepartmentDetail(
        @JsonLongString long id,
        String deptCode,
        String name,
        @JsonLongString Long parentId,
        int sortOrder,
        boolean archived,
        int userCount,
        long createdAt,
        long updatedAt) {
}
