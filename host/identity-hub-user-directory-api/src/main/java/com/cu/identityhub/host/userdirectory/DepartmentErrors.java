package com.cu.identityhub.host.userdirectory;

import com.cu.identityhub.core.exception.ErrorDefinition;

/**
 * 部门管理场景的稳定错误定义。
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class DepartmentErrors {

    /** 部门不存在。 */
    public static final ErrorDefinition DEPARTMENT_NOT_FOUND =
            new ErrorDefinition("DEPARTMENT_NOT_FOUND", "Department not found");
    /** 部门编码或同级名称冲突。 */
    public static final ErrorDefinition DEPARTMENT_ALREADY_EXISTS =
            new ErrorDefinition("DEPARTMENT_ALREADY_EXISTS", "Department already exists");
    /** 部门仍有子部门。 */
    public static final ErrorDefinition DEPARTMENT_HAS_CHILDREN =
            new ErrorDefinition("DEPARTMENT_HAS_CHILDREN", "Department still has children");
    /** 部门仍有关联用户。 */
    public static final ErrorDefinition DEPARTMENT_HAS_USERS =
            new ErrorDefinition("DEPARTMENT_HAS_USERS", "Department still has users");
    /** 部门移动会形成环。 */
    public static final ErrorDefinition DEPARTMENT_CYCLE =
            new ErrorDefinition("DEPARTMENT_CYCLE", "Department hierarchy would contain a cycle");
    /** 根部门不允许移动、归档或修改编码。 */
    public static final ErrorDefinition ROOT_DEPARTMENT_IMMUTABLE =
            new ErrorDefinition("ROOT_DEPARTMENT_IMMUTABLE", "Root department cannot be changed");
    /** 部门字段校验失败。 */
    public static final ErrorDefinition INVALID_DEPARTMENT_FIELD =
            new ErrorDefinition("INVALID_DEPARTMENT_FIELD", "Invalid department field");

    private DepartmentErrors() {
    }
}
