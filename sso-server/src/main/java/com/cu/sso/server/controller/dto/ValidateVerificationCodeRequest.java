package com.cu.sso.server.controller.dto;

/**
 * 校验验证码请求体。目标地址由具体渠道解释：邮箱插件接收邮箱，短信插件接收手机号。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class ValidateVerificationCodeRequest {

    /** 本次认证轨迹 ID。 */
    private String traceId;

    /** 验证码目标地址；邮箱或手机号，由当前插件渠道解释。 */
    private String destination;

    /** 用户提交的验证码。 */
    private String code;

    public ValidateVerificationCodeRequest() {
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

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }
}
