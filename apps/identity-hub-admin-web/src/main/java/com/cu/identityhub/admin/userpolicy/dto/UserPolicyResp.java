package com.cu.identityhub.admin.userpolicy.dto;

import com.cu.identityhub.host.userdirectory.UserPolicy;

/**
 * 用户策略响应：密码强度表达式与有效期、失败锁定参数的当前生效值。
 *
 * @param passwordRegex        密码强度正则表达式
 * @param passwordValidityDays 密码有效期天数，0 表示不过期
 * @param lockWindowMinutes    登录失败计数窗口分钟数，0 表示关闭失败锁定
 * @param lockMaxFailures      窗口内失败阈值次数，0 表示关闭失败锁定
 * @param lockDurationMinutes  触发锁定后的锁定时长分钟数
 * @author kewen
 * @since 2026-12-12
 */
public record UserPolicyResp(
        String passwordRegex,
        int passwordValidityDays,
        int lockWindowMinutes,
        int lockMaxFailures,
        int lockDurationMinutes) {

    /**
     * 由域策略视图映射。
     *
     * @param policy 域策略视图
     * @return 响应对象
     */
    public static UserPolicyResp from(UserPolicy policy) {
        return new UserPolicyResp(policy.passwordRegex(), policy.passwordValidityDays(),
                policy.lockWindowMinutes(), policy.lockMaxFailures(), policy.lockDurationMinutes());
    }
}
