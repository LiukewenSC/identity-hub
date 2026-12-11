package com.cu.identityhub.host.userdirectory;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 部门详情：包含编码、父部门、排序、归档状态、关联用户数、
 * 直接主部门人数和含下级主部门人数。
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
        int primaryUserCount,
        int subtreePrimaryUserCount,
        long createdAt,
        long updatedAt) {
}
