package com.cu.identityhub.admin.userpolicy.dto;

/**
 * 更新用户策略请求：整组提交，校验与写入规则由用户目录域服务承载。
 *
 * @param passwordRegex        密码强度正则表达式
 * @param passwordValidityDays 密码有效期天数，0 表示不过期
 * @param lockWindowMinutes    登录失败计数窗口分钟数，0 表示关闭失败锁定
 * @param lockMaxFailures      窗口内失败阈值次数，0 表示关闭失败锁定
 * @param lockDurationMinutes  触发锁定后的锁定时长分钟数
 * @author kewen
 * @since 2026-12-12
 */
public record UpdateUserPolicyReq(
        String passwordRegex,
        int passwordValidityDays,
        int lockWindowMinutes,
        int lockMaxFailures,
        int lockDurationMinutes) {
}
