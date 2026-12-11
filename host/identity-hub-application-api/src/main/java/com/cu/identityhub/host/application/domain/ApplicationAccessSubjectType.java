package com.cu.identityhub.host.application.domain;

/**
 * 应用准入主体类型：与权限域主体类型同名同义，第一段恒为表达式的类型标识。
 *
 * @author kewen
 * @since 2026-12-11
 */
public enum ApplicationAccessSubjectType {

    /** 用户主体，以员工工号 employee_no 标识。 */
    USER,
    /** 部门主体（直属部门，含兼职），以部门编码 dept_code 标识。 */
    DEPT,
    /** 上级部门主体（祖先链命中即含全部下级），以部门编码 dept_code 标识。 */
    RELATIONDEPT,
    /** 角色主体，以权限系统 code + 角色 code 标识。 */
    ROLE,
    /** 部门与角色组合主体，直属部门与角色缺一不可。 */
    DEPT_ROLE;

    /**
     * 判断是否为角色型主体（表达式内嵌系统 code 与角色 code）。
     *
     * @return 角色型返回 true
     */
    public boolean isRoleBased() {
        return this == ROLE || this == DEPT_ROLE;
    }
}
