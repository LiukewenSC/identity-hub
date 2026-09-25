package com.example.logindemo.controller.dto;

public class LoginDataResponse {

    private String clientId;

    public LoginDataResponse() {
    }

    public LoginDataResponse(String clientId) {
        this.clientId = clientId;
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }
}
