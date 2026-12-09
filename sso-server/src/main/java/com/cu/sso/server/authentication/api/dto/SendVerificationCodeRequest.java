package com.cu.sso.server.authentication.api.dto;

/**
 * 发送验证码请求体。目标地址由具体渠道解释：邮箱插件接收邮箱，短信插件接收手机号。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SendVerificationCodeRequest {

    /** 本次认证轨迹 ID。 */
    private String traceId;

    /** 验证码目标地址；邮箱或手机号，由当前插件渠道解释。 */
    private String destination;

    public SendVerificationCodeRequest() {
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }
}
