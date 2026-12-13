package com.cu.identityhub.host.userdirectory;

/**
 * 全局用户策略视图：密码强度表达式、密码有效期与登录失败锁定参数的当前生效值。
 * 数值段为 0 表示该段关闭。
 *
 * @param passwordRegex       密码强度正则表达式，新密码必须全匹配该表达式
 * @param passwordValidityDays 密码有效期天数，0 表示不过期
 * @param lockWindowMinutes   登录失败计数窗口分钟数，0 表示关闭失败锁定
 * @param lockMaxFailures     窗口内失败阈值次数，0 表示关闭失败锁定
 * @param lockDurationMinutes 触发锁定后的锁定时长分钟数
 * @author kewen
 * @since 2026-12-12
 */
public record UserPolicy(
        String passwordRegex,
        int passwordValidityDays,
        int lockWindowMinutes,
        int lockMaxFailures,
        int lockDurationMinutes) {
}
