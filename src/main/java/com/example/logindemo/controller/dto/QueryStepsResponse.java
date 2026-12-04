package com.example.logindemo.controller.dto;

import com.example.logindemo.model.LoginSteps;

/**
 * 查询登录步骤的响应。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class QueryStepsResponse {

    /** 当前步骤快照。 */
    private LoginSteps currentSteps;

    public QueryStepsResponse() {
    }

    public QueryStepsResponse(LoginSteps currentSteps) {
        this.currentSteps = currentSteps;
    }

    public LoginSteps getCurrentSteps() {
        return currentSteps;
    }

    public void setCurrentSteps(LoginSteps currentSteps) {
        this.currentSteps = currentSteps;
    }
}
