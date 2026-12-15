package com.cu.identityhub.host.userdirectory;

import com.cu.identityhub.core.exception.ErrorDefinition;

/**
 * 用户管理场景的稳定错误定义。
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class UserErrors {

    /** 用户不存在。 */
    public static final ErrorDefinition USER_NOT_FOUND =
            new ErrorDefinition("USER_NOT_FOUND", "User not found");
    /** 用户被锁定。 */
    public static final ErrorDefinition USER_IS_LOCKED =
            new ErrorDefinition("USER_IS_LOCKED", "Account is locked");
    /** 用户未启用。 */
    public static final ErrorDefinition USER_IS_NOT_ENABLED =
            new ErrorDefinition("USER_IS_NOT_ENABLED", "Account is disabled");
    /** 提交的旧密码不正确。 */
    public static final ErrorDefinition USER_ERROR_PASSWORD =
            new ErrorDefinition("USER_ERROR_PASSWORD", "Current password is incorrect");
    /** 用户已归档。 */
    public static final ErrorDefinition USER_IS_ARCHIVED =
            new ErrorDefinition("USER_IS_ARCHIVED", "Account is archived");
    /** 工号、用户名、邮箱或手机号冲突。 */
    public static final ErrorDefinition USER_ALREADY_EXISTS =
            new ErrorDefinition("USER_ALREADY_EXISTS", "User already exists");
    /** 用户字段校验失败。 */
    public static final ErrorDefinition INVALID_USER_FIELD =
            new ErrorDefinition("INVALID_USER_FIELD", "Invalid user field");
    /** 主部门缺失或不在提交的部门集合中。 */
    public static final ErrorDefinition INVALID_PRIMARY_DEPARTMENT =
            new ErrorDefinition("INVALID_PRIMARY_DEPARTMENT", "Invalid primary department");
    /** 同一用户重复提交同一部门。 */
    public static final ErrorDefinition DUPLICATE_DEPARTMENT_ASSIGNMENT =
            new ErrorDefinition("DUPLICATE_DEPARTMENT_ASSIGNMENT", "Duplicate department assignment");
    /** 头像文件无效：不存在、类型不符或归属不匹配。 */
    public static final ErrorDefinition AVATAR_FILE_INVALID =
            new ErrorDefinition("AVATAR_FILE_INVALID", "Avatar file is invalid");

    private UserErrors() {
    }
}
