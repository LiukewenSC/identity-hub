package com.example.logindemo.controller.dto;

import com.example.logindemo.model.LoginSteps;

public class FinishAuthResult {

    private LoginSteps currentSteps;
    private boolean needBind;
    private boolean needComplement;
    private String redirectUri;

    public FinishAuthResult() {
    }

    public FinishAuthResult(LoginSteps currentSteps, boolean needBind, boolean needComplement, String redirectUri) {
        this.currentSteps = currentSteps;
        this.needBind = needBind;
        this.needComplement = needComplement;
        this.redirectUri = redirectUri;
    }

    public LoginSteps getCurrentSteps() {
        return currentSteps;
    }

    public void setCurrentSteps(LoginSteps currentSteps) {
        this.currentSteps = currentSteps;
    }

    public boolean isNeedBind() {
        return needBind;
    }

    public void setNeedBind(boolean needBind) {
        this.needBind = needBind;
    }

    public boolean isNeedComplement() {
        return needComplement;
    }

    public void setNeedComplement(boolean needComplement) {
        this.needComplement = needComplement;
    }

    public String getRedirectUri() {
        return redirectUri;
    }

    public void setRedirectUri(String redirectUri) {
        this.redirectUri = redirectUri;
    }
}
