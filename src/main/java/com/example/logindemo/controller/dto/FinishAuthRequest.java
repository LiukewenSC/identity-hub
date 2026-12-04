package com.example.logindemo.controller.dto;

/**
 * 完成第一步认证的请求体（遗留 DTO）：当前控制器直接从缓存请求体提取 traceId，
 * 未读取该 DTO。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class FinishAuthRequest {

    /** 登录态 ID；当前未被读取。 */
    private String loginStateId;

    /** 认证轨迹 ID；当前直接从请求体提取，不经该 DTO。 */
    private String traceId;

    public FinishAuthRequest() {
    }

    public String getLoginStateId() {
        return loginStateId;
    }

    public void setLoginStateId(String loginStateId) {
        this.loginStateId = loginStateId;
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }
}
