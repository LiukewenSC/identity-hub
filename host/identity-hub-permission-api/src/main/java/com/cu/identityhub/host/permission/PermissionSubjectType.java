package com.cu.identityhub.host.permission;

/**
 * 主体类型：决定主体表达式里 code 段的数量。
 *
 * @author kewen
 * @since 2026-12-10
 */
public enum PermissionSubjectType {

    /** 用户主体，使用 employee_no。 */
    USER(1),
    /** 角色主体，使用角色 code。 */
    ROLE(1),
    /** 部门主体，使用 dept_code。 */
    DEPT(1),
    /** 部门严格子孙主体，使用 dept_code。 */
    RELATIONDEPT(1),
    /** 部门与角色组合主体，使用 dept_code + 角色 code。 */
    DEPT_ROLE(2);

    /** code 段数量。 */
    private final int codeCount;

    PermissionSubjectType(int codeCount) {
        this.codeCount = codeCount;
    }

    /** 返回 code 段数量。 */
    public int codeCount() {
        return codeCount;
    }

    /**
     * 是否携带权限系统 code 段：仅角色型主体携带（系统 code 与角色 code 相邻成对），
     * 用户与部门型主体与权限系统无关、只带自身 code。
     *
     * @return 角色型返回 true
     */
    public boolean requiresSystemCode() {
        return this == ROLE || this == DEPT_ROLE;
    }
}
