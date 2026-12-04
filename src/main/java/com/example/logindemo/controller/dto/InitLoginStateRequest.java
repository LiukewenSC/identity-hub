package com.example.logindemo.controller.dto;

/**
 * 初始化登录态的请求体；spCode 可选。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class InitLoginStateRequest {

    /** SSO 入口生成的加密载荷；为空时使用默认应用 demo_app。 */
    private String spCode;

    public InitLoginStateRequest() {
    }

    public String getSpCode() {
        return spCode;
    }

    public void setSpCode(String spCode) {
        this.spCode = spCode;
    }
}
