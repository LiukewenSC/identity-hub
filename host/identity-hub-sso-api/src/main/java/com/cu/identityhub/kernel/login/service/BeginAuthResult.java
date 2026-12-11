package com.cu.identityhub.kernel.login.service;

/**
 * 发起认证的结果：认证入口 URL 与新创建的认证轨迹 ID。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class BeginAuthResult {

    /** 认证入口 URL：跳转类认证用于重定向，内联类认证用于渲染对应表单。 */
    private final String locationURL;

    /** 新创建的认证轨迹 ID（PENDING），完成认证时回传。 */
    private final String traceId;

    public BeginAuthResult(String locationURL, String traceId) {
        this.locationURL = locationURL;
        this.traceId = traceId;
    }

    public String getLocationURL() {
        return locationURL;
    }

    public String getTraceId() {
        return traceId;
    }
}
