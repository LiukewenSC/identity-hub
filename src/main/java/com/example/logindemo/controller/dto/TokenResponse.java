package com.example.logindemo.controller.dto;

/**
 * OAuth2 token 响应字段形状（遗留 DTO）：当前 /oauth/token 直接返回 Map，
 * 未使用该 DTO。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class TokenResponse {

    /** 访问令牌（Access Token）。 */
    private String access_token;

    /** token 类型；当前实现为 Bearer。 */
    private String token_type;

    /** 过期秒数；来自 AppProperties.accessTokenTtlSeconds。 */
    private int expires_in;

    public TokenResponse() {
    }

    public TokenResponse(String access_token, String token_type, int expires_in) {
        this.access_token = access_token;
        this.token_type = token_type;
        this.expires_in = expires_in;
    }

    public String getAccess_token() {
        return access_token;
    }

    public void setAccess_token(String access_token) {
        this.access_token = access_token;
    }

    public String getToken_type() {
        return token_type;
    }

    public void setToken_type(String token_type) {
        this.token_type = token_type;
    }

    public int getExpires_in() {
        return expires_in;
    }

    public void setExpires_in(int expires_in) {
        this.expires_in = expires_in;
    }
}
