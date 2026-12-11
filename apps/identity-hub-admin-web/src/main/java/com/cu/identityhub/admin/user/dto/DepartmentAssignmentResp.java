package com.cu.identityhub.admin.user.dto;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 用户与部门的归属关系响应：主部门或兼职部门。
 *
 * @param deptId   部门 ID
 * @param deptCode 部门编码
 * @param deptName 部门名称
 * @param primary  是否主部门
 * @author kewen
 * @since 2026-12-10
 */
public record DepartmentAssignmentResp(
        @JsonLongString long deptId,
        String deptCode,
        String deptName,
        boolean primary) {
}
