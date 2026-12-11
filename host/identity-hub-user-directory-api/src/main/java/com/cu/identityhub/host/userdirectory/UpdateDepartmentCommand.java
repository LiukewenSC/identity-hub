package com.cu.identityhub.host.userdirectory;

/**
 * 修改部门命令：字段为空时保留原值，部门编码不可修改。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record UpdateDepartmentCommand(
        String name,
        Long parentId,
        Integer sortOrder) {
}
