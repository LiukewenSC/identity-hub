package com.cu.sso.user.directory;

import com.cu.sso.core.json.JsonLongString;

import java.util.List;

/**
 * 部门树节点：children 为直接子部门，按排序值和 ID 稳定排序。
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
        List<DepartmentNode> children) {
}
