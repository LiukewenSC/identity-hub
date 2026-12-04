package com.example.logindemo.controller.dto;

/**
 * 撤销第一步认证的请求体（遗留 DTO）：当前 undo_step1_authn 通过
 * {@code @LoginStateParam} 从请求体解析 loginStateId，未读取该 DTO。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class UndoRequest {

    /** 登录态 ID；当前未被读取。 */
    private String loginStateId;

    public UndoRequest() {
    }

    public String getLoginStateId() {
        return loginStateId;
    }

    public void setLoginStateId(String loginStateId) {
        this.loginStateId = loginStateId;
    }
}
