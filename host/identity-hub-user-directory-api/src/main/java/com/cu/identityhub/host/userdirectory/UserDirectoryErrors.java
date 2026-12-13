package com.cu.identityhub.host.userdirectory;

import com.cu.identityhub.core.exception.ErrorDefinition;

/**
 * 用户目录通用错误定义：用于无法归类到用户或部门具体字段的场景。
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class UserDirectoryErrors {

    /** 通用字段校验失败。 */
    public static final ErrorDefinition INVALID_FIELD =
            new ErrorDefinition("INVALID_FIELD", "Invalid field");

    /** 密码不满足当前强度策略。 */
    public static final ErrorDefinition PASSWORD_POLICY_VIOLATION =
            new ErrorDefinition("PASSWORD_POLICY_VIOLATION", "Password does not satisfy the password policy");

    private UserDirectoryErrors() {
    }
}
