package com.example.logindemo.controller.dto;

import com.example.logindemo.model.LoginSteps;

/**
 * 初始化登录态的响应。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class InitLoginStateResponse {

    /** 新建登录态 ID（LS_ 前缀）。 */
    private String loginStateId;

    /** 当前步骤快照；命中已有会话时可能已推进到后续阶段。 */
    private LoginSteps currentSteps;

    public InitLoginStateResponse() {
    }

    public InitLoginStateResponse(String loginStateId, LoginSteps currentSteps) {
        this.loginStateId = loginStateId;
        this.currentSteps = currentSteps;
    }

    public String getLoginStateId() {
        return loginStateId;
    }

    public void setLoginStateId(String loginStateId) {
        this.loginStateId = loginStateId;
    }

    public LoginSteps getCurrentSteps() {
        return currentSteps;
    }

    public void setCurrentSteps(LoginSteps currentSteps) {
        this.currentSteps = currentSteps;
    }
}
