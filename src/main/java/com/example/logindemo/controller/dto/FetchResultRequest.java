package com.example.logindemo.controller.dto;

/**
 * 获取登录结果的请求体（遗留 DTO）：当前 fetch_result 通过 {@code @LoginStateParam}
 * 从请求体解析 loginStateId，未读取该 DTO。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class FetchResultRequest {

    /** 登录态 ID；当前未被读取。 */
    private String loginStateId;

    /** 应用侧用户 UUID；当前未被读取。 */
    private String applicationUserUuid;

    public FetchResultRequest() {
    }

    public String getLoginStateId() {
        return loginStateId;
    }

    public void setLoginStateId(String loginStateId) {
        this.loginStateId = loginStateId;
    }

    public String getApplicationUserUuid() {
        return applicationUserUuid;
    }

    public void setApplicationUserUuid(String applicationUserUuid) {
        this.applicationUserUuid = applicationUserUuid;
    }
}
