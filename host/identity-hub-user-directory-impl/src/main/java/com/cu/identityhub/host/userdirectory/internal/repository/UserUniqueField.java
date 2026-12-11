package com.cu.identityhub.host.userdirectory.internal.repository;

/**
 * 用户唯一性字段，避免在业务层拼接列名。
 *
 * @author kewen
 * @since 2026-12-09
 */
public enum UserUniqueField {

    /** 工号。 */
    EMPLOYEE_NO,

    /** 用户名。 */
    USERNAME,

    /** 邮箱。 */
    EMAIL,

    /** 手机号。 */
    PHONE
}
