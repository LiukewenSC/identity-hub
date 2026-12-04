package com.example.logindemo.controller.dto;

/**
 * 前端登录数据响应。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class LoginDataResponse {

    /** OAuth2 客户端 ID；当前接口固定返回 demo_app。 */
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
