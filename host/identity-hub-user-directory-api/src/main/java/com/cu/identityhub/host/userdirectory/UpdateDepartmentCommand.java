package com.cu.identityhub.host.userdirectory;

import java.util.Map;

/**
 * 修改部门命令：字段为空时保留原值，部门编码不可修改，字典映射按需全量替换。
 *
 * @param dicts 部门类型字典编码到字符串值映射；null 表示保持原值
 * @author kewen
 * @since 2026-12-08
 */
public record UpdateDepartmentCommand(
        String name,
        Long parentId,
        Integer sortOrder,
        Map<String, String> dicts) {
}
