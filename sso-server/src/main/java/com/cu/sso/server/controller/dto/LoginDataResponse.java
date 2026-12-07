package com.cu.sso.server.controller.dto;

/**
 * 前端登录数据响应。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class LoginDataResponse {

    /** 默认应用的 applicationKey；未配置默认应用时为 null。 */
    private String clientId;

    public LoginDataResponse() {
    }

    public LoginDataResponse(String clientId) {
        this.clientId = clientId;
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }
}
