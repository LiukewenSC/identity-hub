package com.example.logindemo.service;

import java.util.Map;

/**
 * OAuth2 端点服务：授权码换取 Access Token、用 Access Token 获取用户信息。
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface OAuthService {

    /** 用 authorization_code 换取 Access Token：先校验客户端，再原子消费授权码；返回 access_token、token_type、expires_in。 */
    Map<String, Object> exchangeToken(String grantType, String code,
                                       String clientId, String clientSecret, String redirectUri);

    /** 校验 Access Token 并返回用户声明（sub、preferred_username、name、email、phone_number）。 */
    Map<String, Object> getUserInfo(String accessToken);
}
