package com.example.logindemo.service;

import com.example.logindemo.model.LoginSteps;

/**
 * Internal result object for initLoginState.
 */
public class LoginInitResult {

    private final String loginStateId;
    private final LoginSteps currentSteps;

    public LoginInitResult(String loginStateId, LoginSteps currentSteps) {
        this.loginStateId = loginStateId;
        this.currentSteps = currentSteps;
    }

    public String getLoginStateId() {
        return loginStateId;
    }

    public LoginSteps getCurrentSteps() {
        return currentSteps;
    }
}
