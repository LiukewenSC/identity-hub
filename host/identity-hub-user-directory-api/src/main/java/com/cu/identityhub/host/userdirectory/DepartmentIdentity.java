package com.cu.identityhub.host.userdirectory;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 部门身份视图：只包含权限主体解析需要的稳定标识和层级字段。
 *
 * @param id       部门 ID，仅内部关联
 * @param deptCode 稳定部门编码
 * @param name     部门名称
 * @param parentId 父部门 ID；根部门为空
 * @param archived 是否已归档
 * @author kewen
 * @since 2026-12-10
 */
public record DepartmentIdentity(
        @JsonLongString long id,
        String deptCode,
        String name,
        @JsonLongString Long parentId,
        boolean archived) {
}
