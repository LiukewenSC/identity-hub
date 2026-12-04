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

/**
 * OAuth2 应用插件：登录完成时签发一次性授权码，
 * 并生成 GET 跳转指令把 code 与 state 送回 SP。
 *
 * @author kewen
 * @since 2026-11-26
 */
@Component
public class OAuth2ApplicationPlugin implements ApplicationPlugin {

    /** 授权码仓储，用于持久化一次性授权码。 */
    private final OAuthCodeRepository oAuthCodeRepository;

    /** 应用仓储，用于解析目标应用的 clientId。 */
    private final OAuthApplicationRepository oAuthApplicationRepository;

    /** 应用配置，提供授权码 TTL。 */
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

    /**
     * 生成授权码并落库，然后构造 GET 跳转指令（code、state 作为 query 参数）；
     * redirectUri 为空时回退到 /sp/callback。
     */
    @Override
    public CrossSiteRedirectDirective generateCsrd(LoginState loginState,
                                                   String applicationUserUuid,
                                                   String redirectUri,
                                                   String state) {
        // 1. 授权码与登录态 ID 一样使用独立随机值，并设置短有效期。
        String code = "CO_" + UUID.randomUUID().toString().replace("-", "");
        long now = Instant.now().getEpochSecond();

        // 根据登录态中的目标应用找 clientId；配置缺失时回退到 demo_app。
        String clientId = null;
        if (loginState.getApplicationId() != null) {
            OAuthApplication app = oAuthApplicationRepository
                    .findByApplicationId(loginState.getApplicationId())
                    .orElse(null);
            if (app != null) {
                clientId = app.getClientId();
            }
        }

        // 2. 授权码同时关联用户、客户端、回跳地址、state 与登录会话，供 token 端点核验。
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

        // 3. CSRD 描述浏览器应如何回到 SP：GET 请求携带 code，state 存在时原样带回。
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
