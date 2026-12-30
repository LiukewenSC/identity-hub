package com.cu.identityhub.host.userdirectory;

import java.util.Map;

/**
 * 创建部门命令：parentId 为空时挂在根部门下，可同时携带部门类型字典值。
 *
 * @param dicts 部门类型字典编码到字符串值映射；null 表示不写字典值
 * @author kewen
 * @since 2026-12-08
 */
public record CreateDepartmentCommand(
        String deptCode,
        String name,
        Long parentId,
        Integer sortOrder,
        Map<String, String> dicts) {
}
