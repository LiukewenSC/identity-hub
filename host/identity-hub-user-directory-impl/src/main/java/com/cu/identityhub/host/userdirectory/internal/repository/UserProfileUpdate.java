package com.cu.identityhub.host.userdirectory.internal.repository;

/**
 * 修改用户资料时写入账号表的字段集合。
 *
 * @param username   用户名
 * @param name       姓名
 * @param nickName   昵称
 * @param email      邮箱
 * @param phone      手机号
 * @param gender     性别
 * @param updateTime 更新时间
 * @author kewen
 * @since 2026-12-09
 */
public record UserProfileUpdate(
        String username,
        String name,
        String nickName,
        String email,
        String phone,
        Integer gender,
        long updateTime) {
}
