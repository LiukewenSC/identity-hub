package com.example.logindemo.controller.dto;

import java.util.List;

public class LogoutResponse {

    private String redirectUri;
    private List<String> spLogoutUrls;

    public LogoutResponse() {
    }

    public LogoutResponse(String redirectUri, List<String> spLogoutUrls) {
        this.redirectUri = redirectUri;
        this.spLogoutUrls = spLogoutUrls;
    }

    public String getRedirectUri() {
        return redirectUri;
    }

    public void setRedirectUri(String redirectUri) {
        this.redirectUri = redirectUri;
    }

    public List<String> getSpLogoutUrls() {
        return spLogoutUrls;
    }

    public void setSpLogoutUrls(List<String> spLogoutUrls) {
        this.spLogoutUrls = spLogoutUrls;
    }
}
