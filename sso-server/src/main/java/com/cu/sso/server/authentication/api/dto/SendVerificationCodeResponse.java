package com.cu.sso.server.authentication.api.dto;

/**
 * 发送验证码响应：返回本次发送后的重发冷却秒数，供前端倒计时。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SendVerificationCodeResponse {

    /** 重发冷却秒数。 */
    private int resendAfterSeconds;

    public SendVerificationCodeResponse() {
    }

    public SendVerificationCodeResponse(int resendAfterSeconds) {
        this.resendAfterSeconds = resendAfterSeconds;
    }

    public int getResendAfterSeconds() {
        return resendAfterSeconds;
    }

    public void setResendAfterSeconds(int resendAfterSeconds) {
        this.resendAfterSeconds = resendAfterSeconds;
    }
}
