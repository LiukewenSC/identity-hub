package com.cu.identityhub.host.permission;

import com.cu.identityhub.core.exception.ErrorDefinition;

/**
 * 权限系统稳定错误定义。
 *
 * @author kewen
 * @since 2026-12-10
 */
public final class PermissionSystemErrors {

    /** 权限系统不存在。 */
    public static final ErrorDefinition PERMISSION_SYSTEM_NOT_FOUND =
            new ErrorDefinition("PERMISSION_SYSTEM_NOT_FOUND", "Permission system not found");
    /** 权限系统 code 已存在。 */
    public static final ErrorDefinition PERMISSION_SYSTEM_ALREADY_EXISTS =
            new ErrorDefinition("PERMISSION_SYSTEM_ALREADY_EXISTS", "Permission system already exists");
    /** 内置权限系统受保护。 */
    public static final ErrorDefinition BUILTIN_PERMISSION_SYSTEM_PROTECTED =
            new ErrorDefinition("BUILTIN_PERMISSION_SYSTEM_PROTECTED", "Built-in permission system is protected");
    /** 权限系统仍被引用。 */
    public static final ErrorDefinition PERMISSION_SYSTEM_HAS_REFERENCES =
            new ErrorDefinition("PERMISSION_SYSTEM_HAS_REFERENCES", "Permission system still has references");
    /** 权限系统已禁用。 */
    public static final ErrorDefinition PERMISSION_SYSTEM_DISABLED =
            new ErrorDefinition("PERMISSION_SYSTEM_DISABLED", "Permission system is disabled");
    /** 字段校验失败。 */
    public static final ErrorDefinition INVALID_FIELD =
            new ErrorDefinition("INVALID_FIELD", "Invalid field");
    /** code 格式非法。 */
    public static final ErrorDefinition INVALID_CODE =
            new ErrorDefinition("INVALID_CODE", "Invalid code");
    /** 主体表达式非法。 */
    public static final ErrorDefinition INVALID_SUBJECT =
            new ErrorDefinition("INVALID_SUBJECT", "Invalid permission subject");
    /** 角色不存在。 */
    public static final ErrorDefinition ROLE_NOT_FOUND =
            new ErrorDefinition("ROLE_NOT_FOUND", "Role not found");
    /** 角色 code 已存在。 */
    public static final ErrorDefinition ROLE_ALREADY_EXISTS =
            new ErrorDefinition("ROLE_ALREADY_EXISTS", "Role already exists");
    /** 角色仍被授权引用。 */
    public static final ErrorDefinition ROLE_HAS_GRANTS =
            new ErrorDefinition("ROLE_HAS_GRANTS", "Role is still referenced by grants");
    /** 用户不存在。 */
    public static final ErrorDefinition USER_NOT_FOUND =
            new ErrorDefinition("USER_NOT_FOUND", "User not found");
    /** 用户已归档或不可用。 */
    public static final ErrorDefinition USER_UNAVAILABLE =
            new ErrorDefinition("USER_UNAVAILABLE", "User is unavailable");
    /** 功能不存在。 */
    public static final ErrorDefinition FUNCTION_NOT_FOUND =
            new ErrorDefinition("FUNCTION_NOT_FOUND", "Function not found");
    /** 功能 code 已存在。 */
    public static final ErrorDefinition FUNCTION_ALREADY_EXISTS =
            new ErrorDefinition("FUNCTION_ALREADY_EXISTS", "Function already exists");
    /** 功能已禁用。 */
    public static final ErrorDefinition FUNCTION_DISABLED =
            new ErrorDefinition("FUNCTION_DISABLED", "Function is disabled");
    /** 操作码非法或不在功能目录。 */
    public static final ErrorDefinition INVALID_OPERATION =
            new ErrorDefinition("INVALID_OPERATION", "Invalid operation");
    /** 授权行不存在。 */
    public static final ErrorDefinition GRANT_NOT_FOUND =
            new ErrorDefinition("GRANT_NOT_FOUND", "Grant not found");
    /** 授权行已存在。 */
    public static final ErrorDefinition GRANT_ALREADY_EXISTS =
            new ErrorDefinition("GRANT_ALREADY_EXISTS", "Grant already exists");
    /** 菜单不存在。 */
    public static final ErrorDefinition MENU_NOT_FOUND =
            new ErrorDefinition("MENU_NOT_FOUND", "Menu not found");
    /** 菜单 code 已存在。 */
    public static final ErrorDefinition MENU_ALREADY_EXISTS =
            new ErrorDefinition("MENU_ALREADY_EXISTS", "Menu already exists");
    /** 菜单仍有子节点。 */
    public static final ErrorDefinition MENU_HAS_CHILDREN =
            new ErrorDefinition("MENU_HAS_CHILDREN", "Menu still has children");
    /** 菜单层级成环。 */
    public static final ErrorDefinition MENU_CYCLE =
            new ErrorDefinition("MENU_CYCLE", "Menu hierarchy would contain a cycle");
    /** 菜单类型非法。 */
    public static final ErrorDefinition INVALID_MENU_TYPE =
            new ErrorDefinition("INVALID_MENU_TYPE", "Invalid menu type");
    /** 跨权限系统引用。 */
    public static final ErrorDefinition CROSS_SYSTEM_REFERENCE =
            new ErrorDefinition("CROSS_SYSTEM_REFERENCE", "Cross-system reference is not allowed");
    /** 主体引用的用户、部门或角色不存在。 */
    public static final ErrorDefinition SUBJECT_NOT_FOUND =
            new ErrorDefinition("SUBJECT_NOT_FOUND", "Permission subject does not exist");
    /** 主体引用的用户、部门或角色不可用。 */
    public static final ErrorDefinition SUBJECT_UNAVAILABLE =
            new ErrorDefinition("SUBJECT_UNAVAILABLE", "Permission subject is unavailable");
    /** 内置系统管理员角色受保护（不可删除、不可禁用）。 */
    public static final ErrorDefinition BUILTIN_ADMIN_ROLE_PROTECTED =
            new ErrorDefinition("BUILTIN_ADMIN_ROLE_PROTECTED", "Built-in platform admin role is protected");
    /** 至少保留一名系统管理员持有者（不可移除最后一个有效持有者）。 */
    public static final ErrorDefinition LAST_PLATFORM_ADMIN_PROTECTED =
            new ErrorDefinition("LAST_PLATFORM_ADMIN_PROTECTED", "At least one platform admin holder must remain");
    /** 应用实例绑定非法。 */
    public static final ErrorDefinition INVALID_PERMISSION_SYSTEM_BINDING =
            new ErrorDefinition("INVALID_PERMISSION_SYSTEM_BINDING", "Invalid permission system binding");
    /** 管理端当前用户未被授予接口所需功能操作（或接口未登记标注）。 */
    public static final ErrorDefinition ADMIN_FUNCTION_FORBIDDEN =
            new ErrorDefinition("ADMIN_FUNCTION_FORBIDDEN", "Admin function forbidden");
    /** 内置系统管理员的种子通配授权行受保护（不可删除或替换清空）。 */
    public static final ErrorDefinition PLATFORM_ADMIN_GRANT_PROTECTED =
            new ErrorDefinition("PLATFORM_ADMIN_GRANT_PROTECTED", "Built-in platform admin grants are protected");

    private PermissionSystemErrors() {
    }
}
