package com.example.logindemo.controller.dto;

public class FinishAuthRequest {

    private String loginStateId;
    private String traceId;

    public FinishAuthRequest() {
    }

    public String getLoginStateId() {
        return loginStateId;
    }

    public void setLoginStateId(String loginStateId) {
        this.loginStateId = loginStateId;
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }
}
