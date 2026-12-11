package com.cu.identityhub.admin.application.dto;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 新增应用准入行请求：以结构化主键选择引用对象，表达式由服务端建构。
 *
 * @param subjectType 主体类型：USER/DEPT/RELATIONDEPT/ROLE/DEPT_ROLE
 * @param userId      用户主键（仅 USER）
 * @param deptId      部门主键（DEPT/RELATIONDEPT/DEPT_ROLE）
 * @param roleId      角色主键（ROLE/DEPT_ROLE）
 * @author kewen
 * @since 2026-12-11
 */
public record AddApplicationAccessGrantReq(
        String subjectType,
        @JsonLongString Long userId,
        @JsonLongString Long deptId,
        @JsonLongString Long roleId) {
}
