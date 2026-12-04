package com.example.logindemo.controller.dto;

import java.util.List;

/**
 * 登出响应。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class LogoutResponse {

    /** 登出后的跳转地址；当前固定为 /sp/index.html。 */
    private String redirectUri;

    /** 需要联动登出的 SP 地址列表；当前固定为空列表。 */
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
