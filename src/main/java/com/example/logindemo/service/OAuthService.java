package com.example.logindemo.service;

import com.example.logindemo.config.AppProperties;
import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.model.OAuthApplication;
import com.example.logindemo.model.OAuthCode;
import com.example.logindemo.model.UdAccount;
import com.example.logindemo.repository.OAuthApplicationRepository;
import com.example.logindemo.repository.OAuthCodeRepository;
import com.example.logindemo.repository.UdAccountRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class OAuthService {

    private final OAuthApplicationRepository oAuthApplicationRepository;
    private final OAuthCodeRepository oAuthCodeRepository;
    private final UdAccountRepository udAccountRepository;
    private final AppProperties appProperties;

    private final ConcurrentHashMap<String, AccessTokenInfo> tokenStore = new ConcurrentHashMap<>();

    public OAuthService(OAuthApplicationRepository oAuthApplicationRepository,
                        OAuthCodeRepository oAuthCodeRepository,
                        UdAccountRepository udAccountRepository,
                        AppProperties appProperties) {
        this.oAuthApplicationRepository = oAuthApplicationRepository;
        this.oAuthCodeRepository = oAuthCodeRepository;
        this.udAccountRepository = udAccountRepository;
        this.appProperties = appProperties;
    }

    public Map<String, Object> exchangeToken(String grantType, String code,
                                              String clientId, String clientSecret, String redirectUri) {
        if (!"authorization_code".equals(grantType)) {
            throw new BusinessException("unsupported_grant_type", "Only authorization_code is supported");
        }
        if (clientId == null || clientSecret == null) {
            throw new BusinessException("invalid_client", "client_id and client_secret are required");
        }

        // IMPORTANT: Validate client_secret BEFORE consuming the code
        OAuthApplication app = oAuthApplicationRepository.findByClientId(clientId)
                .orElseThrow(() -> new BusinessException("invalid_client", "Unknown client_id"));
        if (!app.getClientSecret().equals(clientSecret)) {
            throw new BusinessException("invalid_client", "Invalid client_secret");
        }

        // Now consume the code (atomic one-time use)
        Optional<OAuthCode> codeOpt = oAuthCodeRepository.consumeCode(code);
        if (codeOpt.isEmpty()) {
            throw new BusinessException("invalid_grant", "Invalid, expired, or already used authorization code");
        }

        OAuthCode oAuthCode = codeOpt.get();

        // Validate client_id matches
        if (!clientId.equals(oAuthCode.getClientId())) {
            throw new BusinessException("invalid_grant", "Code was issued to a different client");
        }

        // Validate redirect_uri matches
        if (redirectUri != null && !redirectUri.equals(oAuthCode.getRedirectUri())) {
            throw new BusinessException("invalid_grant", "redirect_uri mismatch");
        }

        // Generate access token
        String accessToken = "AT_" + UUID.randomUUID().toString().replace("-", "");
        long now = Instant.now().getEpochSecond();

        AccessTokenInfo tokenInfo = new AccessTokenInfo();
        tokenInfo.udAccountUuid = oAuthCode.getUdAccountUuid();
        tokenInfo.clientId = clientId;
        tokenInfo.createdAt = now;
        tokenInfo.expiresAt = now + appProperties.getAccessTokenTtlSeconds();
        tokenStore.put(accessToken, tokenInfo);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("access_token", accessToken);
        result.put("token_type", "Bearer");
        result.put("expires_in", appProperties.getAccessTokenTtlSeconds());
        return result;
    }

    public Map<String, Object> getUserInfo(String accessToken) {
        AccessTokenInfo tokenInfo = tokenStore.get(accessToken);
        if (tokenInfo == null) {
            throw new BusinessException("invalid_token", "Access token not found or expired");
        }
        if (tokenInfo.expiresAt < Instant.now().getEpochSecond()) {
            tokenStore.remove(accessToken);
            throw new BusinessException("invalid_token", "Access token expired");
        }

        UdAccount account = udAccountRepository.findByUuid(tokenInfo.udAccountUuid)
                .orElseThrow(() -> new BusinessException("invalid_token", "User not found"));

        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", account.getUuid());
        claims.put("preferred_username", account.getUsername());
        claims.put("name", account.getDisplayName());
        claims.put("email", account.getEmail());
        claims.put("phone_number", account.getPhone());
        return claims;
    }

    static class AccessTokenInfo {
        String udAccountUuid;
        String clientId;
        long createdAt;
        long expiresAt;
    }
}
