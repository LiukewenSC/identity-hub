package com.cu.identityhub.host.userdirectory.internal.repository;

/**
 * 用户状态字段，供仓储做显式列更新。
 *
 * @author kewen
 * @since 2026-12-09
 */
public enum UserStatus {

    /** 账号总开关。 */
    ENABLED,

    /** 管理员锁定。 */
    LOCKED,

    /** 归档标记。 */
    ARCHIVED
}
