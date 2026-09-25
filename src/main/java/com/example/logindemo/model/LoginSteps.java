package com.example.logindemo.model;

public class LoginSteps {

    private LoginStage stage;
    private String loginFlow;
    private String applicationId;
    private String applicationName;
    private String bindSessionId;
    private String requireSetPasswordReason;

    public LoginSteps() {
    }

    public static LoginSteps fromLoginState(LoginState state) {
        LoginSteps steps = new LoginSteps();
        steps.setStage(state.getStage());
        steps.setLoginFlow(state.getLoginFlow());
        steps.setApplicationId(state.getApplicationId());
        steps.setApplicationName(state.getApplicationName());
        steps.setBindSessionId(state.getBindSessionId());
        steps.setRequireSetPasswordReason(state.getRequireSetPasswordReason());
        return steps;
    }

    public LoginStage getStage() {
        return stage;
    }

    public void setStage(LoginStage stage) {
        this.stage = stage;
    }

    public String getLoginFlow() {
        return loginFlow;
    }

    public void setLoginFlow(String loginFlow) {
        this.loginFlow = loginFlow;
    }

    public String getApplicationId() {
        return applicationId;
    }

    public void setApplicationId(String applicationId) {
        this.applicationId = applicationId;
    }

    public String getApplicationName() {
        return applicationName;
    }

    public void setApplicationName(String applicationName) {
        this.applicationName = applicationName;
    }

    public String getBindSessionId() {
        return bindSessionId;
    }

    public void setBindSessionId(String bindSessionId) {
        this.bindSessionId = bindSessionId;
    }

    public String getRequireSetPasswordReason() {
        return requireSetPasswordReason;
    }

    public void setRequireSetPasswordReason(String requireSetPasswordReason) {
        this.requireSetPasswordReason = requireSetPasswordReason;
    }
}
