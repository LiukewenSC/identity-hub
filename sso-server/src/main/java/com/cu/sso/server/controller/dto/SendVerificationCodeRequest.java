package com.cu.sso.server.controller.dto;

/**
 * 发送验证码请求体。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SendVerificationCodeRequest {

    /** 本次认证轨迹 ID。 */
    private String traceId;

    /** 验证码目标邮箱。 */
    private String email;

    public SendVerificationCodeRequest() {
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }
}
