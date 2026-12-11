package com.cu.identityhub.host.userdirectory.internal.repository;

/**
 * 创建用户时写入账号表的字段集合，不包含密码和部门关系。
 *
 * @param employeeNo 工号
 * @param username   用户名
 * @param name       姓名
 * @param nickName   昵称
 * @param email      邮箱
 * @param phone      手机号
 * @param gender     性别
 * @param enabled    是否启用
 * @param createTime 创建时间
 * @param updateTime 更新时间
 * @author kewen
 * @since 2026-12-09
 */
public record UserCreateRow(
        String employeeNo,
        String username,
        String name,
        String nickName,
        String email,
        String phone,
        Integer gender,
        boolean enabled,
        long createTime,
        long updateTime) {
}
