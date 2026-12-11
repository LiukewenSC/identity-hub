package com.cu.identityhub.kernel.authentication.api.dto;

/**
 * 发送验证码的响应：返回重发冷却时间，供前端倒计时。
 *
 * @param resendAfterSeconds 重发冷却秒数
 * @author kewen
 * @since 2026-12-07
 */
public record SendVerificationCodeResp(int resendAfterSeconds) {
}
