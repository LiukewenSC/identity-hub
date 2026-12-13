package com.cu.identityhub.plugin.authentication.core.model;

/**
 * 宿主回调交付给插件的本地账号视图：包含身份字段与账号状态，不含任何口令材料。
 *
 * @param userId      本地用户数字 ID
 * @param employeeNo  对外稳定工号
 * @param username    登录用户名
 * @param displayName 显示名
 * @param email       邮箱
 * @param phone       手机号
 * @param enabled     是否启用
 * @param locked      是否被管理员锁定
 * @param archived    是否归档
 * @param temporarilyLocked 是否处于失败锁定截止期内（只给布尔，不交付截止时间）
 * @author kewen
 * @since 2026-12-11
 */
public record LocalAccountView(long userId, String employeeNo, String username, String displayName,
                               String email, String phone, boolean enabled, boolean locked, boolean archived,
                               boolean temporarilyLocked) {
}
