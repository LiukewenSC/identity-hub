package com.cu.sso.user.directory;

/**
 * 用户目录管理异常：携带稳定的错误类型和字段名，由宿主映射为管理 API 错误。
 *
 * @author kewen
 * @since 2026-12-08
 */
public final class UserDirectoryException extends RuntimeException {

    /** 稳定错误类型。 */
    public enum Code {
        /** 用户不存在。 */
        USER_NOT_FOUND,
        /** 工号、用户名、邮箱或手机号冲突。 */
        USER_ALREADY_EXISTS,
        /** 部门不存在。 */
        DEPARTMENT_NOT_FOUND,
        /** 部门编码或同级名称冲突。 */
        DEPARTMENT_ALREADY_EXISTS,
        /** 部门仍有子部门。 */
        DEPARTMENT_HAS_CHILDREN,
        /** 部门仍有关联用户。 */
        DEPARTMENT_HAS_USERS,
        /** 主部门缺失或不在提交的部门集合中。 */
        INVALID_PRIMARY_DEPARTMENT,
        /** 同一用户重复提交同一部门。 */
        DUPLICATE_DEPARTMENT_ASSIGNMENT,
        /** 移动部门会形成环。 */
        DEPARTMENT_CYCLE,
        /** 根部门不允许移动、归档或修改编码。 */
        ROOT_DEPARTMENT_IMMUTABLE,
        /** 普通字段校验失败。 */
        INVALID_FIELD
    }

    private final Code code;

    private final String field;

    public UserDirectoryException(Code code, String field, String message) {
        super(message);
        this.code = code;
        this.field = field;
    }

    public Code getCode() {
        return code;
    }

    public String getField() {
        return field;
    }
}
