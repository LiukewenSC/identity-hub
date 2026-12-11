package com.cu.identityhub.host.permission;

import java.util.List;

/**
 * 主体表达式：类型打头，段序为类型、自身 code、系统 code 与角色 code。
 *
 * <p>`USER:&lt;employee_no&gt;`、`DEPT:&lt;dept_code&gt;`、`RELATIONDEPT:&lt;dept_code&gt;`
 * 不带系统段；`ROLE:&lt;system_code&gt;:&lt;role_code&gt;` 与
 * `DEPT_ROLE:&lt;dept_code&gt;:&lt;system_code&gt;:&lt;role_code&gt;` 系统与角色相邻成对。</p>
 *
 * @param systemCode 权限系统 code；仅角色型（ROLE/DEPT_ROLE）有值，其余类型为 null
 * @param type       主体类型
 * @param codes      主体 code 段（不含系统 code）：USER 为工号，DEPT 系为部门 code，ROLE 为角色 code，DEPT_ROLE 为部门 + 角色
 * @author kewen
 * @since 2026-12-10
 */
public record PermissionSubject(String systemCode, PermissionSubjectType type, List<String> codes) {

    /**
     * 校验并复制主体字段。
     *
     * @throws IllegalArgumentException 字段为空、code 段数不匹配或系统 code 与类型不匹配时抛出
     */
    public PermissionSubject {
        if (type == null || codes == null) {
            throw new IllegalArgumentException("subject fields are required");
        }
        if (type.requiresSystemCode() && systemCode == null) {
            throw new IllegalArgumentException("systemCode is required for role subjects");
        }
        if (!type.requiresSystemCode() && systemCode != null) {
            throw new IllegalArgumentException("systemCode is not allowed for non-role subjects");
        }
        if (codes.size() != type.codeCount()) {
            throw new IllegalArgumentException("subject code count does not match type");
        }
        codes = List.copyOf(codes);
    }

    /** 返回标准主体表达式（类型打头）。 */
    public String value() {
        return switch (type) {
            case USER, DEPT, RELATIONDEPT -> type.name() + ":" + String.join(":", codes);
            case ROLE -> type.name() + ":" + systemCode + ":" + codes.get(0);
            case DEPT_ROLE -> type.name() + ":" + codes.get(0) + ":" + systemCode + ":" + codes.get(1);
        };
    }
}
