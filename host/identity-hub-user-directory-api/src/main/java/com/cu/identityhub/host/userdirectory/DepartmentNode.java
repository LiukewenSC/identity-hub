package com.cu.identityhub.host.userdirectory;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.List;

/**
 * 部门树节点：children 为直接子部门，按排序值和 ID 稳定排序；
 * userCount 为全部关联数，primaryUserCount 为直接主部门人数，
 * subtreePrimaryUserCount 为含全部未归档后代的主部门人数。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record DepartmentNode(
        @JsonLongString long id,
        String deptCode,
        String name,
        @JsonLongString Long parentId,
        int sortOrder,
        boolean archived,
        int userCount,
        int primaryUserCount,
        int subtreePrimaryUserCount,
        List<DepartmentNode> children) {
}
