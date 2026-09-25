package com.example.logindemo.controller.dto;

public class FetchResultRequest {

    private String loginStateId;
    private String applicationUserUuid;

    public FetchResultRequest() {
    }

    public String getLoginStateId() {
        return loginStateId;
    }

    public void setLoginStateId(String loginStateId) {
        this.loginStateId = loginStateId;
    }

    public String getApplicationUserUuid() {
        return applicationUserUuid;
    }

    public void setApplicationUserUuid(String applicationUserUuid) {
        this.applicationUserUuid = applicationUserUuid;
    }
}
