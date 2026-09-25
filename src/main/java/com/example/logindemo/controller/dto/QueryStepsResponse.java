package com.example.logindemo.controller.dto;

import com.example.logindemo.model.LoginSteps;

public class QueryStepsResponse {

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
