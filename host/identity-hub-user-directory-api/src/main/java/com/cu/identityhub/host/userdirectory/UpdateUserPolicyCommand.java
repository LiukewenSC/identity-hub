package com.cu.identityhub.host.userdirectory;

/**
 * 更新全局用户策略命令：整组提交，域服务校验通过后整组写入。
 *
 * @param passwordRegex       密码强度正则表达式
 * @param passwordValidityDays 密码有效期天数，0 表示不过期
 * @param lockWindowMinutes   登录失败计数窗口分钟数，0 表示关闭失败锁定
 * @param lockMaxFailures     窗口内失败阈值次数，0 表示关闭失败锁定
 * @param lockDurationMinutes 触发锁定后的锁定时长分钟数
 * @author kewen
 * @since 2026-12-12
 */
public record UpdateUserPolicyCommand(
        String passwordRegex,
        int passwordValidityDays,
        int lockWindowMinutes,
        int lockMaxFailures,
        int lockDurationMinutes) {
}
