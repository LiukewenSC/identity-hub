package com.example.logindemo.plugin.impl;

import com.example.logindemo.config.AppProperties;
import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.model.AuthTrace;
import com.example.logindemo.model.AuthType;
import com.example.logindemo.model.EnterpriseAuth;
import com.example.logindemo.model.OidcAuthContext;
import com.example.logindemo.model.UdAccount;
import com.example.logindemo.oidc.OidcAuthorizationUrlBuilder;
import com.example.logindemo.oidc.OidcIdTokenValidator;
import com.example.logindemo.oidc.OidcPluginConfig;
import com.example.logindemo.oidc.OidcTokenClient;
import com.example.logindemo.oidc.OidcTokenResponse;
import com.example.logindemo.plugin.AuthResult;
import com.example.logindemo.plugin.RedirectAuthenticationPlugin;
import com.example.logindemo.plugin.RedirectCallbackRequest;
import com.example.logindemo.repository.AuthTraceRepository;
import com.example.logindemo.repository.OidcAuthContextRepository;
import com.example.logindemo.service.impl.LocalUserResolver;
import com.example.logindemo.service.impl.OidcProtocolContextService;
import com.example.logindemo.service.impl.OidcTraceService;
import com.nimbusds.jwt.JWTClaimsSet;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 内置 OIDC 认证插件：按认证源实例配置完成授权码登录、回调校验和本地用户映射。
 *
 * @author kewen
 * @since 2026-12-05
 */
@Component
public class OidcPlugin implements RedirectAuthenticationPlugin {

    /** 登录 Demo 全局配置，仅用于 trace TTL。 */
    private final AppProperties appProperties;

    /** 认证轨迹仓储。 */
    private final AuthTraceRepository authTraceRepository;

    /** OIDC 协议上下文仓储。 */
    private final OidcAuthContextRepository oidcAuthContextRepository;

    /** 用于生成 state、nonce 与 PKCE 上下文的服务。 */
    private final OidcProtocolContextService protocolContextService;

    /** OIDC 授权 URL 构造器。 */
    private final OidcAuthorizationUrlBuilder authorizationUrlBuilder;

    /** OIDC 授权码交换客户端。 */
    private final OidcTokenClient tokenClient;

    /** OIDC ID Token 校验器。 */
    private final OidcIdTokenValidator idTokenValidator;

    /** 协议主体到本地账号的解析服务。 */
    private final LocalUserResolver localUserResolver;

    /** 认证轨迹与协议上下文的事务性回填服务。 */
    private final OidcTraceService traceService;

    public OidcPlugin(AppProperties appProperties,
                      AuthTraceRepository authTraceRepository,
                      OidcAuthContextRepository oidcAuthContextRepository,
                      OidcProtocolContextService protocolContextService,
                      OidcAuthorizationUrlBuilder authorizationUrlBuilder,
                      OidcTokenClient tokenClient,
                      OidcIdTokenValidator idTokenValidator,
                      LocalUserResolver localUserResolver,
                      OidcTraceService traceService) {
        this.appProperties = appProperties;
        this.authTraceRepository = authTraceRepository;
        this.oidcAuthContextRepository = oidcAuthContextRepository;
        this.protocolContextService = protocolContextService;
        this.authorizationUrlBuilder = authorizationUrlBuilder;
        this.tokenClient = tokenClient;
        this.idTokenValidator = idTokenValidator;
        this.localUserResolver = localUserResolver;
        this.traceService = traceService;
    }

    @Override
    public String authenticationPluginId() {
        return "system_plugin_oidc";
    }

    @Override
    public String displayName() {
        return "OIDC Login";
    }


    /** 为 trace 创建并持久化 OIDC 上下文，然后使用当前实例配置返回外部授权 URL。 */
    @Override
    public String buildAuthUrl(EnterpriseAuth enterpriseAuth, String traceId, String redirectUri) {
        OidcPluginConfig config = OidcPluginConfig.fromJson(enterpriseAuth.getAuthPluginAttributes());
        OidcAuthContext context = protocolContextService.createContext(
                traceId, appProperties.getTraceTtlSeconds());
        oidcAuthContextRepository.save(context);
        return authorizationUrlBuilder.build(config, context);
    }

    /** 验证 OIDC 回调、解析本地身份并事务性回填 trace。 */
    @Override
    public AuthResult handleCallback(RedirectCallbackRequest request) {
        Map<String, String> parameters = request.getParameters();
        String state = parameters.get("state");
        if (state == null || state.isBlank()
                || !state.equals(request.getCookies().get(callbackCookieName()))) {
            throw new BusinessException(ErrorCode.OIDC_INVALID_STATE);
        }
        if (parameters.containsKey("error")) {
            return AuthResult.failure(ErrorCode.AUTHENTICATION_FAILED.getCode(),
                    "OIDC authorization was not completed");
        }
        String code = parameters.get("code");
        if (code == null || code.isBlank()) {
            throw new BusinessException(ErrorCode.OIDC_INVALID_STATE);
        }

        OidcAuthContext context = oidcAuthContextRepository.findByState(state)
                .orElseThrow(() -> new BusinessException(ErrorCode.OIDC_INVALID_STATE));
        AuthTrace trace = authTraceRepository.findById(context.getTraceId())
                .orElseThrow(() -> new BusinessException(ErrorCode.OIDC_INVALID_STATE));
        EnterpriseAuth enterpriseAuth = request.getEnterpriseAuth();
        if (!authenticationPluginId().equals(trace.getAuthenticationPluginId())
                || !enterpriseAuth.getEnterpriseAuthId().equals(trace.getEnterpriseAuthId())) {
            throw new BusinessException(ErrorCode.OIDC_INVALID_STATE);
        }

        OidcPluginConfig config = OidcPluginConfig.fromJson(enterpriseAuth.getAuthPluginAttributes());
        OidcTokenResponse tokenResponse = tokenClient.exchangeCode(config, code, context.getCodeVerifier());
        JWTClaimsSet claims = idTokenValidator.validate(config, tokenResponse.getIdToken(), context.getNonce());
        UdAccount account = localUserResolver.resolve(
                claims.getSubject(), enterpriseAuth.getUserFieldMapping());
        Object nameClaim = claims.getClaim("name");
        String displayName = nameClaim instanceof String name ? name : null;
        if (displayName == null || displayName.isBlank()) {
            displayName = account.getDisplayName();
        }

        traceService.markAuthenticated(context, trace, account, claims.getSubject(), displayName);
        return AuthResult.success(account.getUsername(), account.getUuid(), displayName,
                trace.getTraceId(), trace.getLoginStateId());
    }

    /** OIDC 支持作为第一步认证源。 */
    @Override
    public boolean supportFirstAuth() {
        return true;
    }

    /** 当前不实现 OIDC 作为第二步认证源。 */
    @Override
    public boolean supportSecondAuth() {
        return false;
    }

    @Override
    public String callbackCookieName() {
        return "oidc_state";
    }
}
