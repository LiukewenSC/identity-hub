package com.example.logindemo.service;

import java.util.Map;

public interface OAuthService {

    Map<String, Object> exchangeToken(String grantType, String code,
                                       String clientId, String clientSecret, String redirectUri);

    Map<String, Object> getUserInfo(String accessToken);
}
