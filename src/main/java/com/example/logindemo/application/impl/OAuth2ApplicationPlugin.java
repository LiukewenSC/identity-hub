package com.example.logindemo.application.impl;

import com.example.logindemo.application.ApplicationPlugin;
import com.example.logindemo.config.AppProperties;
import com.example.logindemo.model.CrossSiteRedirectDirective;
import com.example.logindemo.model.KeyValue;
import com.example.logindemo.model.LoginState;
import com.example.logindemo.model.OAuthApplication;
import com.example.logindemo.model.OAuthCode;
import com.example.logindemo.repository.OAuthApplicationRepository;
import com.example.logindemo.repository.OAuthCodeRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Component
public class OAuth2ApplicationPlugin implements ApplicationPlugin {

    private final OAuthCodeRepository oAuthCodeRepository;
    private final OAuthApplicationRepository oAuthApplicationRepository;
    private final AppProperties appProperties;

    public OAuth2ApplicationPlugin(OAuthCodeRepository oAuthCodeRepository,
                                   OAuthApplicationRepository oAuthApplicationRepository,
                                   AppProperties appProperties) {
        this.oAuthCodeRepository = oAuthCodeRepository;
        this.oAuthApplicationRepository = oAuthApplicationRepository;
        this.appProperties = appProperties;
    }

    @Override
    public String getPluginId() {
        return "oauth2";
    }

    @Override
    public boolean supportResponseCsrd() {
        return true;
    }

    @Override
    public CrossSiteRedirectDirective generateCsrd(LoginState loginState,
                                                   String applicationUserUuid,
                                                   String redirectUri,
                                                   String state) {
        // 1. Generate authorization code
        String code = "CO_" + UUID.randomUUID().toString().replace("-", "");
        long now = Instant.now().getEpochSecond();

        // Resolve clientId from application
        String clientId = null;
        if (loginState.getApplicationId() != null) {
            OAuthApplication app = oAuthApplicationRepository
                    .findByApplicationId(loginState.getApplicationId())
                    .orElse(null);
            if (app != null) {
                clientId = app.getClientId();
            }
        }

        // 2. Persist OAuthCode
        OAuthCode oAuthCode = new OAuthCode();
        oAuthCode.setCode(code);
        oAuthCode.setClientId(clientId != null ? clientId : "demo_app");
        oAuthCode.setUdAccountUuid(applicationUserUuid);
        oAuthCode.setRedirectUri(redirectUri != null ? redirectUri : "/sp/callback");
        oAuthCode.setState(state);
        oAuthCode.setSessionId(loginState.getBindSessionId());
        oAuthCode.setCreatedAt(now);
        oAuthCode.setExpiresAt(now + appProperties.getOauthCodeTtlSeconds());
        oAuthCodeRepository.save(oAuthCode);

        // 3. Build CSRD (GET redirect with code + state params)
        CrossSiteRedirectDirective csrd = new CrossSiteRedirectDirective();
        csrd.setAction(redirectUri != null ? redirectUri : "/sp/callback");
        csrd.setMethod("GET");

        List<KeyValue> params = new ArrayList<>();
        params.add(new KeyValue("code", code));
        if (state != null) {
            params.add(new KeyValue("state", state));
        }
        csrd.setParameters(params);
        csrd.setPostParameters(List.of());

        return csrd;
    }
}
