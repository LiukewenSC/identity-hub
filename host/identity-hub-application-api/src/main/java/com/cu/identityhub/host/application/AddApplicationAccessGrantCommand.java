package com.cu.identityhub.host.application;

import com.cu.identityhub.host.application.domain.ApplicationAccessSubjectType;

/**
 * 新增应用准入行命令：以结构化主键选择引用对象，表达式由服务端按稳定 code 建构。
 *
 * <p>{@code USER} 需要 {@code userId}；{@code DEPT}/{@code RELATIONDEPT} 需要 {@code deptId}；
 * {@code ROLE} 需要 {@code roleId}；{@code DEPT_ROLE} 需要 {@code deptId} 与 {@code roleId}。
 * 不相关字段应为空，服务端按类型校验必填。</p>
 *
 * @param subjectType 主体类型
 * @param userId      用户主键（仅 USER）
 * @param deptId      部门主键（DEPT/RELATIONDEPT/DEPT_ROLE）
 * @param roleId      角色主键（ROLE/DEPT_ROLE）
 * @author kewen
 * @since 2026-12-11
 */
public record AddApplicationAccessGrantCommand(
        ApplicationAccessSubjectType subjectType,
        Long userId,
        Long deptId,
        Long roleId) {
}
