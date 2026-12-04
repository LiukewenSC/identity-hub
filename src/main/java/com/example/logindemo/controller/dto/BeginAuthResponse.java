package com.example.logindemo.controller.dto;

/**
 * 发起第一步认证的响应：认证入口 URL 与认证轨迹 ID。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class BeginAuthResponse {

    /** 认证入口 URL：跳转类认证用于重定向，内联类认证用于渲染对应表单。 */
    private String locationURL;

    /** 认证轨迹 ID，完成认证时回传。 */
    private String traceId;

    public BeginAuthResponse() {
    }

    public BeginAuthResponse(String locationURL, String traceId) {
        this.locationURL = locationURL;
        this.traceId = traceId;
    }

    public String getLocationURL() {
        return locationURL;
    }

    public void setLocationURL(String locationURL) {
        this.locationURL = locationURL;
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }
}
