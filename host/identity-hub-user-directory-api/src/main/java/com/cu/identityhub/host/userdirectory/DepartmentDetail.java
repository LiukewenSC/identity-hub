package com.cu.identityhub.host.userdirectory;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.Map;

/**
 * 部门详情：包含编码、父部门、排序、归档状态、关联用户数、
 * 直接主部门人数、含下级主部门人数与 DEPT 类型有效字典值。
 *
 * @param dicts DEPT 类型有效字典值映射（已保存值或默认值）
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
        long updatedAt,
        Map<String, String> dicts) {
}
