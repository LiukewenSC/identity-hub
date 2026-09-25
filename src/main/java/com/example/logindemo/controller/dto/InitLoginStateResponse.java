package com.example.logindemo.controller.dto;

import com.example.logindemo.model.LoginSteps;

public class InitLoginStateResponse {

    private String loginStateId;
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
