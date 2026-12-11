package com.cu.identityhub.host.userdirectory;

/**
 * 创建部门命令：parentId 为空时挂在根部门下。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record CreateDepartmentCommand(
        String deptCode,
        String name,
        Long parentId,
        Integer sortOrder) {
}
